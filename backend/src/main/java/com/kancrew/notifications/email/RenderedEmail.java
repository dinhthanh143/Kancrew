package com.kancrew.notifications.email;

public record RenderedEmail(
        String subject,
        String htmlBody
) {
}
