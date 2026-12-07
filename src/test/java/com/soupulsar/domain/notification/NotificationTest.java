package com.soupulsar.domain.notification;

import com.soupulsar.domain.model.enums.NotificationType;
import com.soupulsar.domain.model.notification.Notification;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NotificationTest {

    private static final Instant NOW = Instant.parse("2026-08-01T12:00:00Z");

    @Test
    void createShouldBuildUnreadNotification() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        Notification notification = Notification.create(userId, NotificationType.SESSION_SCHEDULED, "  Título  ", "Mensagem", sessionId, "key", NOW);

        assertNotNull(notification.getId());
        assertEquals(userId, notification.getUserId());
        assertEquals(sessionId, notification.getSessionId());
        assertEquals("Título", notification.getTitle());
        assertFalse(notification.isRead());
        assertNull(notification.getReadAt());
        assertEquals(NOW, notification.getCreatedAt());
        assertTrue(notification.belongsTo(userId));
        assertFalse(notification.belongsTo(UUID.randomUUID()));
    }

    @Test
    void createShouldRejectMissingRequiredFields() {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        NotificationType type = NotificationType.SESSION_SCHEDULED;

        assertThrows(IllegalArgumentException.class, () -> Notification.create(null, type, "t", "m", sessionId, "k", NOW));
        assertThrows(IllegalArgumentException.class, () -> Notification.create(userId, null, "t", "m", sessionId, "k", NOW));
        assertThrows(IllegalArgumentException.class, () -> Notification.create(userId, type, " ", "m", sessionId, "k", NOW));
        assertThrows(IllegalArgumentException.class, () -> Notification.create(userId, type, "t", null, sessionId, "k", NOW));
        assertThrows(IllegalArgumentException.class, () -> Notification.create(userId, type, "t", "m", null, "k", NOW));
        assertThrows(IllegalArgumentException.class, () -> Notification.create(userId, type, "t", "m", sessionId, "", NOW));
        assertThrows(IllegalArgumentException.class, () -> Notification.create(userId, type, "t", "m", sessionId, "k", null));
    }

    @Test
    void createShouldRejectTitleExceedingMaxLength() {
        String longTitle = "a".repeat(Notification.MAX_TITLE_LENGTH + 1);
        assertThrows(IllegalArgumentException.class, () -> Notification.create(UUID.randomUUID(), NotificationType.SESSION_SCHEDULED,
                longTitle, "m", UUID.randomUUID(), "k", NOW));
    }

    @Test
    void markAsReadShouldSetReadAtOnlyOnce() {
        Notification notification = Notification.create(UUID.randomUUID(), NotificationType.SESSION_SCHEDULED, "t", "m", UUID.randomUUID(), "k", NOW);
        Instant firstRead = NOW.plusSeconds(60);

        notification.markAsRead(firstRead);
        notification.markAsRead(firstRead.plusSeconds(60));

        assertTrue(notification.isRead());
        assertEquals(firstRead, notification.getReadAt());
    }

    @Test
    void markAsReadShouldRejectNullTimestamp() {
        Notification notification = Notification.create(UUID.randomUUID(), NotificationType.SESSION_SCHEDULED, "t", "m", UUID.randomUUID(), "k", NOW);
        assertThrows(IllegalArgumentException.class, () -> notification.markAsRead(null));
    }
}
