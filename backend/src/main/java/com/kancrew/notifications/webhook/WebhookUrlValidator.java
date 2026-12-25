package com.kancrew.notifications.webhook;

import com.kancrew.common.FieldErrorDetail;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.config.WebhookProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;

@Component
public class WebhookUrlValidator {

    @FunctionalInterface
    public interface DnsResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    public record SsrfCheckResult(boolean allowed, String normalizedUrl, String errorMessage) {
    }

    private final WebhookProperties webhookProperties;
    private final DnsResolver dnsResolver;

    @Autowired
    public WebhookUrlValidator(WebhookProperties webhookProperties) {
        this(webhookProperties, InetAddress::getAllByName);
    }

    WebhookUrlValidator(WebhookProperties webhookProperties, DnsResolver dnsResolver) {
        this.webhookProperties = webhookProperties;
        this.dnsResolver = dnsResolver;
    }

    public String validateUrlOrThrow(String rawUrl, String fieldName) {
        SsrfCheckResult result = checkUrlSafety(rawUrl);
        if (!result.allowed()) {
            throw new BadRequestException(
                    "WEBHOOK_URL_BLOCKED",
                    result.errorMessage(),
                    List.of(new FieldErrorDetail(fieldName, result.errorMessage()))
            );
        }
        return result.normalizedUrl();
    }

    public SsrfCheckResult checkUrlSafety(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return new SsrfCheckResult(false, null, "Webhook URL is required");
        }
        String trimmed = rawUrl.trim();
        if (trimmed.length() > 500) {
            return new SsrfCheckResult(false, null, "Webhook URL must not exceed 500 characters");
        }

        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            return new SsrfCheckResult(false, null, "Webhook URL format is invalid");
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (webhookProperties.isRequireHttps()) {
            if (!"https".equals(scheme)) {
                return new SsrfCheckResult(false, null, "Webhook URL must use https:// in production");
            }
        } else if (!"https".equals(scheme) && !"http".equals(scheme)) {
            return new SsrfCheckResult(false, null, "Webhook URL must use http:// or https://");
        }

        if (uri.getRawUserInfo() != null) {
            return new SsrfCheckResult(false, null, "Webhook URL must not contain embedded credentials");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return new SsrfCheckResult(false, null, "Webhook URL must specify a valid hostname");
        }

        String normalizedHost = unwrapIpv6Host(host).toLowerCase(Locale.ROOT);
        if (isBlockedHostname(normalizedHost)) {
            return new SsrfCheckResult(false, null, "Webhook URL host is blocked by SSRF policy");
        }

        int port = uri.getPort();
        if (port > 65535 || port == 0) {
            return new SsrfCheckResult(false, null, "Webhook URL port is invalid");
        }

        InetAddress[] resolvedAddresses;
        try {
            resolvedAddresses = dnsResolver.resolve(normalizedHost);
        } catch (UnknownHostException ex) {
            return new SsrfCheckResult(false, null, "Webhook host could not be resolved safely");
        }

        if (resolvedAddresses == null || resolvedAddresses.length == 0) {
            return new SsrfCheckResult(false, null, "Webhook host resolved to no addresses");
        }

        for (InetAddress address : resolvedAddresses) {
            if (isDisallowedIpAddress(address)) {
                return new SsrfCheckResult(false, null, "Webhook target resolves to a private, loopback, or restricted IP range");
            }
        }

        return new SsrfCheckResult(true, trimmed, null);
    }

    static boolean isDisallowedIpAddress(InetAddress address) {
        if (address == null) {
            return true;
        }
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }

        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address && bytes.length == 4) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            // 0.0.0.0/8 (this network)
            if (b0 == 0) return true;
            // 10.0.0.0/8 (private)
            if (b0 == 10) return true;
            // 100.64.0.0/10 (CGNAT)
            if (b0 == 100 && b1 >= 64 && b1 <= 127) return true;
            // 127.0.0.0/8 (loopback)
            if (b0 == 127) return true;
            // 169.254.0.0/16 (link-local & cloud metadata 169.254.169.254)
            if (b0 == 169 && b1 == 254) return true;
            // 172.16.0.0/12 (private)
            if (b0 == 172 && b1 >= 16 && b1 <= 31) return true;
            // 192.168.0.0/16 (private)
            if (b0 == 192 && b1 == 168) return true;
            // 198.18.0.0/15 (benchmarking private)
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;
            return false;
        }

        if (address instanceof Inet6Address && bytes.length == 16) {
            int firstByte = bytes[0] & 0xFF;
            // fc00::/7 Unique Local Addresses
            if ((firstByte & 0xFE) == 0xFC) {
                return true;
            }
            // fe80::/10 Link-Local
            if (firstByte == 0xFE && (bytes[1] & 0xC0) == 0x80) {
                return true;
            }
            // ::ffff:0:0/96 IPv4-mapped IPv6 address — inspect embedded IPv4 bytes
            boolean ipv4Mapped = true;
            for (int i = 0; i < 10; i++) {
                if (bytes[i] != 0) {
                    ipv4Mapped = false;
                    break;
                }
            }
            if (ipv4Mapped && (bytes[10] & 0xFF) == 0xFF && (bytes[11] & 0xFF) == 0xFF) {
                byte[] ipv4Bytes = new byte[] { bytes[12], bytes[13], bytes[14], bytes[15] };
                try {
                    return isDisallowedIpAddress(InetAddress.getByAddress(ipv4Bytes));
                } catch (UnknownHostException ignored) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isBlockedHostname(String host) {
        if (host.equals("localhost")
                || host.endsWith(".localhost")
                || host.endsWith(".local")
                || host.endsWith(".internal")
                || host.equals("metadata.google.internal")
                || host.equals("0.0.0.0")
                || host.equals("::1")
                || host.equals("::")) {
            return true;
        }
        return false;
    }

    private static String unwrapIpv6Host(String host) {
        if (host.startsWith("[") && host.endsWith("]") && host.length() > 2) {
            return host.substring(1, host.length() - 1);
        }
        return host;
    }
}
