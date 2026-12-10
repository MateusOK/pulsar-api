package com.soupulsar.application.notification.listener;

import com.soupulsar.domain.event.SessionCancelledEvent;
import com.soupulsar.domain.event.SessionCompletedEvent;
import com.soupulsar.domain.event.SessionCompletionRequestedEvent;
import com.soupulsar.domain.event.SessionConfirmedEvent;
import com.soupulsar.domain.event.SessionRescheduledEvent;
import com.soupulsar.domain.model.enums.NotificationType;
import com.soupulsar.domain.model.enums.SessionCancelledBy;
import com.soupulsar.domain.model.notification.Notification;
import com.soupulsar.domain.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionNotificationListenerTest {

    private static final Instant NOW = Instant.parse("2026-08-01T12:00:00Z");

    private NotificationRepository notificationRepository;
    private SessionNotificationListener listener;

    private UUID sessionId;
    private UUID specialistId;
    private UUID clientId;
    private LocalDateTime startAt;
    private LocalDateTime endAt;

    @BeforeEach
    void setUp() {
        notificationRepository = mock(NotificationRepository.class);
        when(notificationRepository.saveIfAbsent(any())).thenReturn(true);
        Clock clock = Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo"));
        listener = new SessionNotificationListener(notificationRepository, clock);

        sessionId = UUID.randomUUID();
        specialistId = UUID.randomUUID();
        clientId = UUID.randomUUID();
        startAt = LocalDateTime.of(2026, 8, 10, 14, 0);
        endAt = startAt.plusHours(1);
    }

    @Test
    void shouldNotifySpecialistWhenSessionIsConfirmed() {
        listener.onSessionConfirmed(new SessionConfirmedEvent(sessionId, specialistId, clientId, startAt, endAt));

        Notification notification = captureSingleNotification();
        assertEquals(specialistId, notification.getUserId());
        assertEquals(NotificationType.SESSION_SCHEDULED, notification.getType());
        assertEquals(sessionId, notification.getSessionId());
        assertEquals("SESSION_SCHEDULED:" + sessionId + ":" + specialistId, notification.getDedupKey());
        assertFalse(notification.isRead());
        assertNull(notification.getReadAt());
        assertEquals(NOW, notification.getCreatedAt());
        assertNotNull(notification.getId());
    }

    @Test
    void shouldNotifyClientWhenSessionIsRescheduledUsingNewStartInDedupKey() {
        LocalDateTime newStart = startAt.plusDays(1);
        listener.onSessionRescheduled(new SessionRescheduledEvent(sessionId, specialistId, clientId, startAt, newStart, newStart.plusHours(1)));

        Notification notification = captureSingleNotification();
        assertEquals(clientId, notification.getUserId());
        assertEquals(NotificationType.SESSION_RESCHEDULED, notification.getType());
        assertEquals("SESSION_RESCHEDULED:" + sessionId + ":" + clientId + ":" + newStart, notification.getDedupKey());
    }

    @Test
    void shouldGenerateDistinctDedupKeysForSuccessiveReschedules() {
        LocalDateTime firstNewStart = startAt.plusDays(1);
        LocalDateTime secondNewStart = startAt.plusDays(2);

        listener.onSessionRescheduled(new SessionRescheduledEvent(sessionId, specialistId, clientId, startAt, firstNewStart, firstNewStart.plusHours(1)));
        listener.onSessionRescheduled(new SessionRescheduledEvent(sessionId, specialistId, clientId, firstNewStart, secondNewStart, secondNewStart.plusHours(1)));

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, times(2)).saveIfAbsent(captor.capture());
        String firstKey = captor.getAllValues().get(0).getDedupKey();
        String secondKey = captor.getAllValues().get(1).getDedupKey();
        assertFalse(firstKey.equals(secondKey));
    }

    @Test
    void shouldNotifyClientWhenSpecialistCancels() {
        listener.onSessionCancelled(new SessionCancelledEvent(sessionId, specialistId, clientId, specialistId, SessionCancelledBy.SPECIALIST, startAt));

        Notification notification = captureSingleNotification();
        assertEquals(clientId, notification.getUserId());
        assertEquals(NotificationType.SESSION_CANCELLED_BY_SPECIALIST, notification.getType());
        assertEquals("SESSION_CANCELLED_BY_SPECIALIST:" + sessionId + ":" + clientId, notification.getDedupKey());
    }

    @Test
    void shouldNotifySpecialistWhenClientCancels() {
        listener.onSessionCancelled(new SessionCancelledEvent(sessionId, specialistId, clientId, clientId, SessionCancelledBy.CLIENT, startAt));

        Notification notification = captureSingleNotification();
        assertEquals(specialistId, notification.getUserId());
        assertEquals(NotificationType.SESSION_CANCELLED_BY_CLIENT, notification.getType());
        assertEquals("SESSION_CANCELLED_BY_CLIENT:" + sessionId + ":" + specialistId, notification.getDedupKey());
    }

    @Test
    void shouldNotifySpecialistWhenCompletionIsRequested() {
        listener.onSessionCompletionRequested(new SessionCompletionRequestedEvent(sessionId, specialistId, clientId, startAt, endAt));

        Notification notification = captureSingleNotification();
        assertEquals(specialistId, notification.getUserId());
        assertEquals(NotificationType.SESSION_COMPLETION_REQUESTED, notification.getType());
        assertEquals("SESSION_COMPLETION_REQUESTED:" + sessionId + ":" + specialistId, notification.getDedupKey());
    }

    @Test
    void shouldRequestReviewFromClientWhenSessionIsCompleted() {
        listener.onSessionCompleted(new SessionCompletedEvent(sessionId, specialistId, clientId, startAt, endAt));

        Notification notification = captureSingleNotification();
        assertEquals(clientId, notification.getUserId());
        assertEquals(NotificationType.SESSION_REVIEW_REQUESTED, notification.getType());
        assertEquals("SESSION_REVIEW_REQUESTED:" + sessionId + ":" + clientId, notification.getDedupKey());
    }

    @Test
    void shouldDeduplicateRepeatedSessionCompletionNotifications() {
        when(notificationRepository.saveIfAbsent(any())).thenReturn(true, false);
        SessionCompletedEvent event = new SessionCompletedEvent(sessionId, specialistId, clientId, startAt, endAt);

        listener.onSessionCompleted(event);
        assertDoesNotThrow(() -> listener.onSessionCompleted(event));

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, times(2)).saveIfAbsent(captor.capture());
        assertEquals(captor.getAllValues().get(0).getDedupKey(), captor.getAllValues().get(1).getDedupKey());
        assertEquals("SESSION_REVIEW_REQUESTED:" + sessionId + ":" + clientId, captor.getAllValues().get(0).getDedupKey());
    }

    @Test
    void shouldUseSameDedupKeyAndNotFailWhenDuplicateEventIsProcessed() {
        when(notificationRepository.saveIfAbsent(any())).thenReturn(true, false);
        SessionConfirmedEvent event = new SessionConfirmedEvent(sessionId, specialistId, clientId, startAt, endAt);

        listener.onSessionConfirmed(event);
        assertDoesNotThrow(() -> listener.onSessionConfirmed(event));

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository, times(2)).saveIfAbsent(captor.capture());
        assertEquals(captor.getAllValues().get(0).getDedupKey(), captor.getAllValues().get(1).getDedupKey());
        assertEquals(captor.getAllValues().get(0).getUserId(), captor.getAllValues().get(1).getUserId());
    }

    private Notification captureSingleNotification() {
        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).saveIfAbsent(captor.capture());
        return captor.getValue();
    }
}
