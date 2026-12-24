package com.kancrew.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "kancrew.ai")
public class AiProperties {

    private String provider = "gemini";
    private String apiKey = "";
    private String model = "gemini-2.5-flash";
    private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
    private int timeoutSeconds = 25;
    private int maxRetries = 2;
    private int perUserRequestsPerMinute = 10;
    private double inputCostPerMillionUsd = 0.15;
    private double outputCostPerMillionUsd = 0.60;
}
