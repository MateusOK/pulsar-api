package com.soupulsar.domain.model.notification;

import com.soupulsar.domain.model.enums.NotificationType;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Notification {

    public static final int MAX_TITLE_LENGTH = 120;
    public static final int MAX_MESSAGE_LENGTH = 500;
    public static final int MAX_DEDUP_KEY_LENGTH = 255;

    private final UUID id;
    private final UUID userId;
    private final NotificationType type;
    private final String title;
    private final String message;
    private final UUID sessionId;
    private final String dedupKey;
    private boolean read;
    private final Instant createdAt;
    private Instant readAt;

    public static Notification create(
            UUID userId,
            NotificationType type,
            String title,
            String message,
            UUID sessionId,
            String dedupKey,
            Instant createdAt
    ) {
        if (userId == null) {
            throw new IllegalArgumentException("User ID cannot be null.");
        }
        if (type == null) {
            throw new IllegalArgumentException("Notification type cannot be null.");
        }
        String normalizedTitle = normalizeAndValidate(title, "Title", MAX_TITLE_LENGTH);
        String normalizedMessage = normalizeAndValidate(message, "Message", MAX_MESSAGE_LENGTH);
        if (sessionId == null) {
            throw new IllegalArgumentException("Session ID cannot be null.");
        }
        String normalizedDedupKey = normalizeAndValidate(dedupKey, "Dedup key", MAX_DEDUP_KEY_LENGTH);
        if (createdAt == null) {
            throw new IllegalArgumentException("Created timestamp cannot be null.");
        }

        return Notification.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .type(type)
                .title(normalizedTitle)
                .message(normalizedMessage)
                .sessionId(sessionId)
                .dedupKey(normalizedDedupKey)
                .read(false)
                .createdAt(createdAt)
                .readAt(null)
                .build();
    }

    public static Notification restore(
            UUID id,
            UUID userId,
            NotificationType type,
            String title,
            String message,
            UUID sessionId,
            String dedupKey,
            boolean read,
            Instant createdAt,
            Instant readAt
    ) {
        return new Notification(id, userId, type, title, message, sessionId, dedupKey, read, createdAt, readAt);
    }

    public void markAsRead(Instant readAt) {
        if (readAt == null) {
            throw new IllegalArgumentException("Read timestamp cannot be null.");
        }
        if (!this.read) {
            this.read = true;
            this.readAt = readAt;
        }
    }

    public boolean belongsTo(UUID userId) {
        return this.userId.equals(userId);
    }

    private static String normalizeAndValidate(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " cannot be null or blank.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " cannot exceed " + maxLength + " characters.");
        }
        return trimmed;
    }
}
