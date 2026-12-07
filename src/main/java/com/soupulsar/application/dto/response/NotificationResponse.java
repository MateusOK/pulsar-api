package com.soupulsar.application.dto.response;

import com.soupulsar.domain.model.enums.NotificationType;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        NotificationType type,
        String title,
        String message,
        UUID sessionId,
        UUID specialistId,
        boolean read,
        Instant createdAt,
        Instant readAt
) {
}
