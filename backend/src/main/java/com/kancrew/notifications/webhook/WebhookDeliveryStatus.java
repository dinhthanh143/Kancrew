package com.kancrew.notifications.webhook;

public enum WebhookDeliveryStatus {
    SUCCESS,
    FAILED,
    RETRYING,
    BLOCKED_SSRF
}
