package com.kancrew.notifications.webhook;

import com.kancrew.config.WebhookProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

@Component
public class WebhookTransportClient {

    public record HttpDeliveryOutcome(int statusCode, String responseBody) {
    }

    private final HttpClient httpClient;
    private final WebhookProperties webhookProperties;

    public WebhookTransportClient(WebhookProperties webhookProperties) {
        this.webhookProperties = webhookProperties;
        int timeoutMs = Math.max(1000, webhookProperties.getTimeoutMs());
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeoutMs))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public HttpDeliveryOutcome postJson(
            String url,
            String jsonBody,
            Map<String, String> headers
    ) throws IOException, InterruptedException {
        int timeoutMs = Math.max(1000, webhookProperties.getTimeoutMs());
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));

        if (headers != null) {
            headers.forEach(builder::header);
        }

        HttpResponse<String> response = httpClient.send(
                builder.build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
        );
        return new HttpDeliveryOutcome(response.statusCode(), response.body());
    }
}
