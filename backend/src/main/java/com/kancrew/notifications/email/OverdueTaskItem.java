package com.kancrew.notifications.email;

import java.time.Instant;

public record OverdueTaskItem(
        String taskKey,
        String title,
        Instant dueDate,
        String assigneeUsername
) {
}
