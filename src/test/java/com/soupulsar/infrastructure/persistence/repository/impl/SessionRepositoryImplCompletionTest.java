package com.soupulsar.infrastructure.persistence.repository.impl;

import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.infrastructure.persistence.entity.session.SessionEntity;
import com.soupulsar.infrastructure.persistence.repository.SessionJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionRepositoryImplCompletionTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 8, 1, 15, 0);

    private SessionJpaRepository jpaRepository;
    private SessionRepositoryImpl repository;

    @BeforeEach
    void setUp() {
        jpaRepository = mock(SessionJpaRepository.class);
        repository = new SessionRepositoryImpl(jpaRepository);
    }

    @Test
    void findConfirmedSessionsEndedBeforeShouldFilterByConfirmedStatusAndReferenceTime() {
        SessionEntity entity = new SessionEntity();
        entity.setSessionId(UUID.randomUUID());
        entity.setSpecialistId(UUID.randomUUID());
        entity.setClientId(UUID.randomUUID());
        entity.setStartAt(NOW.minusHours(2));
        entity.setEndAt(NOW.minusHours(1));
        entity.setStatus(SessionStatus.CONFIRMED);
        when(jpaRepository.findByStatusAndEndAtLessThanEqual(SessionStatus.CONFIRMED, NOW)).thenReturn(List.of(entity));

        List<Session> sessions = repository.findConfirmedSessionsEndedBefore(NOW);

        assertEquals(1, sessions.size());
        assertEquals(entity.getSessionId(), sessions.get(0).getSessionId());
        verify(jpaRepository).findByStatusAndEndAtLessThanEqual(SessionStatus.CONFIRMED, NOW);
    }

    @Test
    void markAsPendingCompletionIfConfirmedShouldUseConditionalUpdate() {
        UUID sessionId = UUID.randomUUID();
        when(jpaRepository.updateStatusIfMatchesAndEndedBefore(sessionId, SessionStatus.CONFIRMED, SessionStatus.PENDING_COMPLETION, NOW))
                .thenReturn(1);

        assertTrue(repository.markAsPendingCompletionIfConfirmed(sessionId, NOW));
        verify(jpaRepository).updateStatusIfMatchesAndEndedBefore(sessionId, SessionStatus.CONFIRMED, SessionStatus.PENDING_COMPLETION, NOW);
    }

    @Test
    void markAsPendingCompletionIfConfirmedShouldReturnFalseWhenStatusChangedConcurrently() {
        UUID sessionId = UUID.randomUUID();
        when(jpaRepository.updateStatusIfMatchesAndEndedBefore(sessionId, SessionStatus.CONFIRMED, SessionStatus.PENDING_COMPLETION, NOW))
                .thenReturn(0);

        assertFalse(repository.markAsPendingCompletionIfConfirmed(sessionId, NOW));
    }

    @Test
    void markAsCompletedIfConfirmedShouldUseConditionalUpdate() {
        UUID sessionId = UUID.randomUUID();
        when(jpaRepository.updateStatusIfMatchesAndEndedBefore(sessionId, SessionStatus.CONFIRMED, SessionStatus.COMPLETED, NOW))
                .thenReturn(1);

        assertTrue(repository.markAsCompletedIfConfirmed(sessionId, NOW));
        verify(jpaRepository).updateStatusIfMatchesAndEndedBefore(sessionId, SessionStatus.CONFIRMED, SessionStatus.COMPLETED, NOW);
    }

    @Test
    void markAsCompletedIfConfirmedShouldReturnFalseWhenSessionIsNoLongerEligible() {
        UUID sessionId = UUID.randomUUID();
        when(jpaRepository.updateStatusIfMatchesAndEndedBefore(sessionId, SessionStatus.CONFIRMED, SessionStatus.COMPLETED, NOW))
                .thenReturn(0);

        assertFalse(repository.markAsCompletedIfConfirmed(sessionId, NOW));
    }
}
