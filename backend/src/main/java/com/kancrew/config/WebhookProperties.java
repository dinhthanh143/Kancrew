package com.kancrew.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "kancrew.webhook")
public class WebhookProperties {

    private String defaultSigningSecret = "dev-only-kancrew-webhook-signing-secret";
    private String encryptionSecret = "";
    private boolean requireHttps = false;
    private int timeoutMs = 8000;
    private int maxRetries = 2;
}
