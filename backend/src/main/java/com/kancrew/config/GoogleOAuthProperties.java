package com.kancrew.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "kancrew.oauth.google")
public class GoogleOAuthProperties {

    private String clientId = "";
    private String clientSecret = "";
    private String redirectUri = "http://localhost:5173/auth/google/callback";
    private String tokenEndpoint = "https://oauth2.googleapis.com/token";
    private String tokenInfoEndpoint = "https://oauth2.googleapis.com/tokeninfo";
}
