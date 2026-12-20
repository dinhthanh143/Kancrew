package com.kancrew.auth.oauth;

import com.kancrew.common.exception.ServiceUnavailableException;
import com.kancrew.common.exception.UnauthorizedException;
import com.kancrew.config.GoogleOAuthProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;
import java.util.Set;

@Slf4j
@Component
public class RestClientGoogleTokenVerifier implements GoogleTokenVerifier {

    private static final Set<String> VALID_ISSUERS = Set.of(
            "accounts.google.com",
            "https://accounts.google.com"
    );

    private final GoogleOAuthProperties properties;
    private final RestClient restClient;

    public RestClientGoogleTokenVerifier(GoogleOAuthProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = builder.requestFactory(factory).build();
    }

    @Override
    public GoogleUserInfo verifyIdToken(String idToken) {
        ensureConfigured(false);
        if (idToken == null || idToken.isBlank()) {
            throw new UnauthorizedException("INVALID_GOOGLE_TOKEN", "Google ID token is required");
        }
        try {
            Map<String, Object> payload = restClient.get()
                    .uri(properties.getTokenInfoEndpoint() + "?id_token={token}", idToken.trim())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            return parseAndValidatePayload(payload);
        } catch (UnauthorizedException | ServiceUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Google ID token verification failed: {}", ex.getClass().getSimpleName());
            throw new UnauthorizedException("INVALID_GOOGLE_TOKEN", "Invalid Google ID token");
        }
    }

    @Override
    public GoogleUserInfo exchangeCodeAndVerify(String code, String redirectUri) {
        ensureConfigured(true);
        if (code == null || code.isBlank()) {
            throw new UnauthorizedException("INVALID_GOOGLE_CODE", "Google authorization code is required");
        }
        String effectiveRedirect = (redirectUri != null && !redirectUri.isBlank())
                ? redirectUri.trim()
                : properties.getRedirectUri();
        if (!properties.getRedirectUri().equals(effectiveRedirect)) {
            throw new UnauthorizedException("INVALID_REDIRECT_URI", "Google redirect URI mismatch");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code.trim());
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());
        form.add("redirect_uri", effectiveRedirect);
        form.add("grant_type", "authorization_code");

        try {
            Map<String, Object> tokenResponse = restClient.post()
                    .uri(properties.getTokenEndpoint())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});

            Object idTokenObj = tokenResponse == null ? null : tokenResponse.get("id_token");
            if (!(idTokenObj instanceof String idToken) || idToken.isBlank()) {
                throw new UnauthorizedException("INVALID_GOOGLE_CODE", "Google token exchange did not return an ID token");
            }
            return verifyIdToken(idToken);
        } catch (UnauthorizedException | ServiceUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Google code exchange failed: {}", ex.getClass().getSimpleName());
            throw new UnauthorizedException("INVALID_GOOGLE_CODE", "Google authorization code exchange failed");
        }
    }

    private GoogleUserInfo parseAndValidatePayload(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            throw new UnauthorizedException("INVALID_GOOGLE_TOKEN", "Empty Google token payload");
        }
        String aud = asString(payload.get("aud"));
        String iss = asString(payload.get("iss"));
        String sub = asString(payload.get("sub"));
        String email = asString(payload.get("email"));
        boolean emailVerified = parseBoolean(payload.get("email_verified"));

        if (!properties.getClientId().equals(aud)) {
            throw new UnauthorizedException("INVALID_GOOGLE_TOKEN", "Google token audience mismatch");
        }
        if (iss == null || !VALID_ISSUERS.contains(iss)) {
            throw new UnauthorizedException("INVALID_GOOGLE_TOKEN", "Google token issuer invalid");
        }
        if (sub == null || sub.isBlank() || email == null || email.isBlank()) {
            throw new UnauthorizedException("INVALID_GOOGLE_TOKEN", "Google token missing identity claims");
        }

        String fullName = asString(payload.get("name"));
        String avatarUrl = asString(payload.get("picture"));
        return new GoogleUserInfo(sub, email, emailVerified, fullName, avatarUrl);
    }

    private void ensureConfigured(boolean requireSecret) {
        if (properties.getClientId() == null || properties.getClientId().isBlank()) {
            throw new ServiceUnavailableException("GOOGLE_OAUTH_NOT_CONFIGURED", "Google OAuth2 client ID is not configured");
        }
        if (requireSecret && (properties.getClientSecret() == null || properties.getClientSecret().isBlank())) {
            throw new ServiceUnavailableException("GOOGLE_OAUTH_NOT_CONFIGURED", "Google OAuth2 client secret is not configured");
        }
    }

    private String asString(Object val) {
        return val instanceof String s ? s : null;
    }

    private boolean parseBoolean(Object val) {
        if (val instanceof Boolean b) return b;
        if (val instanceof String s) return "true".equalsIgnoreCase(s);
        return false;
    }
}
