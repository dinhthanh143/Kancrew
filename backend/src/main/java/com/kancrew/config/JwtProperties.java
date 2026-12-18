package com.kancrew.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "kancrew.jwt")
public class JwtProperties {

    private String secret;
    private long accessExpirationMs = 900_000L;
    private long refreshExpirationMs = 604_800_000L;
    private String refreshCookieName = "kancrew_refresh_token";
    private boolean cookieSecure = false;
    private String cookieSameSite = "Lax";
    private String cookiePath = "/api/v1/auth";
    private String cookieDomain;
}
