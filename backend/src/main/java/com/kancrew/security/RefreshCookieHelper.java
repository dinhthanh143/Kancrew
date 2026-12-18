package com.kancrew.security;

import com.kancrew.config.JwtProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class RefreshCookieHelper {

    private final JwtProperties properties;

    public RefreshCookieHelper(JwtProperties properties) {
        this.properties = properties;
    }

    public ResponseCookie buildRefreshCookie(String rawRefreshToken) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie
                .from(properties.getRefreshCookieName(), rawRefreshToken)
                .httpOnly(true)
                .secure(properties.isCookieSecure())
                .sameSite(properties.getCookieSameSite())
                .path(properties.getCookiePath())
                .maxAge(Duration.ofMillis(properties.getRefreshExpirationMs()));

        if (properties.getCookieDomain() != null && !properties.getCookieDomain().isBlank()) {
            builder.domain(properties.getCookieDomain());
        }
        return builder.build();
    }

    public ResponseCookie clearRefreshCookie() {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie
                .from(properties.getRefreshCookieName(), "")
                .httpOnly(true)
                .secure(properties.isCookieSecure())
                .sameSite(properties.getCookieSameSite())
                .path(properties.getCookiePath())
                .maxAge(Duration.ZERO);

        if (properties.getCookieDomain() != null && !properties.getCookieDomain().isBlank()) {
            builder.domain(properties.getCookieDomain());
        }
        return builder.build();
    }
}
