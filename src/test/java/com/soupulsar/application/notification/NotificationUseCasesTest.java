package com.soupulsar.application.notification;

import com.soupulsar.application.dto.response.NotificationResponse;
import com.soupulsar.application.dto.response.UnreadNotificationCountResponse;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.exceptions.NotificationNotFoundException;
import com.soupulsar.domain.model.enums.NotificationType;
import com.soupulsar.domain.model.notification.Notification;
import com.soupulsar.domain.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationUseCasesTest {

    private static final Instant NOW = Instant.parse("2026-08-01T12:00:00Z");

    private SecurityUtils securityUtils;
    private NotificationRepository notificationRepository;
    private Clock clock;
    private UUID userId;

    @BeforeEach
    void setUp() {
        securityUtils = mock(SecurityUtils.class);
        notificationRepository = mock(NotificationRepository.class);
        clock = Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo"));
        userId = UUID.randomUUID();
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
    }

    @Test
    void getNotificationsShouldReturnPageForAuthenticatedUser() {
        NotificationResponse item = new NotificationResponse(UUID.randomUUID(), NotificationType.SESSION_SCHEDULED,
                "Título", "Mensagem", UUID.randomUUID(), UUID.randomUUID(), false, NOW, null);
        Page<NotificationResponse> page = new PageImpl<>(List.of(item), PageRequest.of(1, 5), 6);
        when(notificationRepository.findByUserId(eq(userId), eq(false), any(Pageable.class))).thenReturn(page);

        Page<NotificationResponse> result = new GetNotificationsUseCase(securityUtils, notificationRepository).execute(1, 5, false);

        assertSame(page, result);
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository).findByUserId(eq(userId), eq(false), captor.capture());
        assertEquals(1, captor.getValue().getPageNumber());
        assertEquals(5, captor.getValue().getPageSize());
    }

    @Test
    void getNotificationsShouldForwardUnreadOnlyFilter() {
        when(notificationRepository.findByUserId(eq(userId), eq(true), any(Pageable.class))).thenReturn(Page.empty());

        new GetNotificationsUseCase(securityUtils, notificationRepository).execute(0, 10, true);

        verify(notificationRepository).findByUserId(eq(userId), eq(true), any(Pageable.class));
        verify(notificationRepository, never()).findByUserId(any(), eq(false), any());
    }

    @Test
    void getNotificationsShouldApplyDefaultsAndCapPageSize() {
        when(notificationRepository.findByUserId(any(), anyBoolean(), any(Pageable.class))).thenReturn(Page.empty());
        GetNotificationsUseCase useCase = new GetNotificationsUseCase(securityUtils, notificationRepository);

        useCase.execute(null, null, false);
        useCase.execute(-1, 1000, false);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(notificationRepository, org.mockito.Mockito.times(2)).findByUserId(eq(userId), eq(false), captor.capture());
        assertEquals(0, captor.getAllValues().get(0).getPageNumber());
        assertEquals(10, captor.getAllValues().get(0).getPageSize());
        assertEquals(0, captor.getAllValues().get(1).getPageNumber());
        assertEquals(100, captor.getAllValues().get(1).getPageSize());
    }

    @Test
    void countUnreadShouldReturnCountForAuthenticatedUser() {
        when(notificationRepository.countUnreadByUserId(userId)).thenReturn(7L);

        UnreadNotificationCountResponse response = new CountUnreadNotificationsUseCase(securityUtils, notificationRepository).execute();

        assertEquals(7L, response.unreadCount());
        verify(notificationRepository).countUnreadByUserId(userId);
    }

    @Test
    void markAsReadShouldUpdateNotificationOwnedByAuthenticatedUser() {
        Notification notification = Notification.create(userId, NotificationType.SESSION_SCHEDULED, "Título", "Mensagem",
                UUID.randomUUID(), "SESSION_SCHEDULED:key", NOW.minusSeconds(3600));
        when(notificationRepository.findByIdAndUserId(notification.getId(), userId)).thenReturn(Optional.of(notification));

        new MarkNotificationAsReadUseCase(securityUtils, notificationRepository, clock).execute(notification.getId());

        assertTrue(notification.isRead());
        assertEquals(NOW, notification.getReadAt());
        verify(notificationRepository).save(notification);
    }

    @Test
    void markAsReadShouldThrowNotFoundWhenNotificationBelongsToAnotherUser() {
        UUID notificationId = UUID.randomUUID();
        when(notificationRepository.findByIdAndUserId(notificationId, userId)).thenReturn(Optional.empty());

        MarkNotificationAsReadUseCase useCase = new MarkNotificationAsReadUseCase(securityUtils, notificationRepository, clock);

        assertThrows(NotificationNotFoundException.class, () -> useCase.execute(notificationId));
        verify(notificationRepository).findByIdAndUserId(notificationId, userId);
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void markAsReadShouldKeepOriginalReadAtWhenAlreadyRead() {
        Instant originalReadAt = NOW.minusSeconds(600);
        Notification notification = Notification.restore(UUID.randomUUID(), userId, NotificationType.SESSION_SCHEDULED,
                "Título", "Mensagem", UUID.randomUUID(), "key", true, NOW.minusSeconds(3600), originalReadAt);
        when(notificationRepository.findByIdAndUserId(notification.getId(), userId)).thenReturn(Optional.of(notification));

        new MarkNotificationAsReadUseCase(securityUtils, notificationRepository, clock).execute(notification.getId());

        assertEquals(originalReadAt, notification.getReadAt());
    }

    @Test
    void markAllAsReadShouldUseAuthenticatedUserAndClockInstant() {
        when(notificationRepository.markAllAsReadByUserId(userId, NOW)).thenReturn(3);

        int updated = new MarkAllNotificationsAsReadUseCase(securityUtils, notificationRepository, clock).execute();

        assertEquals(3, updated);
        verify(notificationRepository).markAllAsReadByUserId(userId, NOW);
    }
}
