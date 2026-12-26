package com.kancrew.common.logging;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class LogMaskingUtil {

    private static final String MASK = "***";

    private static final Set<String> SENSITIVE_MDC_KEYS = Set.of(
            "password",
            "token",
            "secret",
            "authorization",
            "cookie",
            "apikey",
            "api_key",
            "signingsecret"
    );

    // JWT format: header.payload.signature
    private static final Pattern JWT_PATTERN = Pattern.compile(
            "\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\b"
    );

    // Bearer <opaque-or-jwt>
    private static final Pattern BEARER_PATTERN = Pattern.compile(
            "(?i)(Bearer\\s+)[A-Za-z0-9._~+/=-]{8,}"
    );

    // JSON secret fields: "password": "secret" or "accessToken":"..."
    private static final Pattern JSON_SECRET_PATTERN = Pattern.compile(
            "(?i)(\"(?:password|newPassword|currentPassword|passwordHash|accessToken|refreshToken|rawRefreshToken|token|inviteToken|resetToken|verifyToken|idToken|apiKey|api_key|secret|signingSecret|signingSecretEncrypted|clientSecret|smtpPassword|authorization|X-Kancrew-Signature)\"\\s*:\\s*\")([^\"]+)(\")"
    );

    // Query params & key=value pairs in logs/URLs
    private static final Pattern KV_SECRET_PATTERN = Pattern.compile(
            "(?i)((?:kancrew_refresh_token|refreshToken|refresh_token|accessToken|access_token|id_token|client_secret|signingSecret|signing_secret|apiKey|api_key|smtp_password|password|secret|token|code|X-Kancrew-Signature)\\s*[=:]\\s*)([^&\\s;\"',}\\]]+)"
    );

    // Invitation link token in path: /invite/<rawToken>
    private static final Pattern INVITE_PATH_TOKEN_PATTERN = Pattern.compile(
            "(/invite/)([A-Za-z0-9._~-]{12,})"
    );

    // Connection URI credentials: protocol://user:pass@host
    private static final Pattern URI_PASSWORD_PATTERN = Pattern.compile(
            "(?i)([a-z][a-z0-9+.-]*://[^:\\s/@]+:)([^@\\s/]+)(@)"
    );

    private LogMaskingUtil() {
    }

    public static String mask(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        String masked = input;
        masked = JWT_PATTERN.matcher(masked).replaceAll("[MASKED_JWT]");
        masked = BEARER_PATTERN.matcher(masked).replaceAll("$1" + MASK);
        masked = JSON_SECRET_PATTERN.matcher(masked).replaceAll("$1" + MASK + "$3");
        masked = KV_SECRET_PATTERN.matcher(masked).replaceAll("$1" + MASK);
        masked = INVITE_PATH_TOKEN_PATTERN.matcher(masked).replaceAll("$1" + MASK);
        masked = URI_PASSWORD_PATTERN.matcher(masked).replaceAll("$1" + MASK + "$3");
        return masked;
    }

    public static String maskMdcEntry(String key, String value) {
        if (value == null) {
            return null;
        }
        if (key != null) {
            String lower = key.toLowerCase(Locale.ROOT);
            for (String sensitive : SENSITIVE_MDC_KEYS) {
                if (lower.contains(sensitive)) {
                    return MASK;
                }
            }
        }
        return mask(value);
    }
}
