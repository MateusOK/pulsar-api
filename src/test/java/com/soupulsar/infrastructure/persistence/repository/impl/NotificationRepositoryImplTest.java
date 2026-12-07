package com.soupulsar.infrastructure.persistence.repository.impl;

import com.soupulsar.application.dto.response.NotificationResponse;
import com.soupulsar.domain.model.enums.NotificationType;
import com.soupulsar.domain.model.notification.Notification;
import com.soupulsar.infrastructure.persistence.repository.NotificationJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationRepositoryImplTest {

    private static final Instant NOW = Instant.parse("2026-08-01T12:00:00Z");

    private NotificationJpaRepository jpaRepository;
    private NotificationRepositoryImpl repository;

    @BeforeEach
    void setUp() {
        jpaRepository = mock(NotificationJpaRepository.class);
        repository = new NotificationRepositoryImpl(jpaRepository);
    }

    @Test
    void saveIfAbsentShouldDelegateToIdempotentInsertAndReturnTrueWhenInserted() {
        Notification notification = newNotification();
        when(jpaRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(1);

        boolean inserted = repository.saveIfAbsent(notification);

        assertTrue(inserted);
        verify(jpaRepository).insertIfAbsent(
                notification.getId(),
                notification.getUserId(),
                NotificationType.SESSION_SCHEDULED.name(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getSessionId(),
                notification.getDedupKey(),
                NOW
        );
        verify(jpaRepository, never()).save(any());
    }

    @Test
    void saveIfAbsentShouldReturnFalseWhenDuplicateIsIgnored() {
        when(jpaRepository.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(0);

        assertFalse(repository.saveIfAbsent(newNotification()));
    }

    @Test
    void findByUserIdShouldUseAllQueryWhenUnreadOnlyIsFalse() {
        UUID userId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);
        Page<NotificationResponse> page = Page.empty(pageable);
        when(jpaRepository.findAllByUserId(userId, pageable)).thenReturn(page);

        assertSame(page, repository.findByUserId(userId, false, pageable));
        verify(jpaRepository, never()).findUnreadByUserId(any(), any());
    }

    @Test
    void findByUserIdShouldUseUnreadQueryWhenUnreadOnlyIsTrue() {
        UUID userId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);
        Page<NotificationResponse> page = Page.empty(pageable);
        when(jpaRepository.findUnreadByUserId(userId, pageable)).thenReturn(page);

        assertSame(page, repository.findByUserId(userId, true, pageable));
        verify(jpaRepository, never()).findAllByUserId(any(), any());
    }

    @Test
    void countAndMarkAllShouldBeRestrictedToGivenUser() {
        UUID userId = UUID.randomUUID();
        when(jpaRepository.countByUserIdAndReadFalse(userId)).thenReturn(4L);
        when(jpaRepository.markAllAsReadByUserId(userId, NOW)).thenReturn(4);

        assertEquals(4L, repository.countUnreadByUserId(userId));
        assertEquals(4, repository.markAllAsReadByUserId(userId, NOW));
    }

    private Notification newNotification() {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        return Notification.create(userId, NotificationType.SESSION_SCHEDULED, "Nova sessão confirmada", "Mensagem",
                sessionId, "SESSION_SCHEDULED:" + sessionId + ":" + userId, NOW);
    }
}
