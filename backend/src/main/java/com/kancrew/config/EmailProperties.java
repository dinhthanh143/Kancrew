package com.kancrew.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "kancrew.mail")
public class EmailProperties {

    private boolean enabled = false;
    private String from = "no-reply@kancrew.app";
    private String fromName = "Kancrew";
    private String frontendUrl = "http://localhost:5173";
    private String overdueDigestCron = "0 30 8 * * MON-FRI";
}
