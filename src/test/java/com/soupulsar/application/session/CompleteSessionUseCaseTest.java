package com.soupulsar.application.session;

import com.soupulsar.application.dto.request.CompleteSessionRequest;
import com.soupulsar.application.dto.response.SessionResponse;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.event.SessionCancelledEvent;
import com.soupulsar.domain.event.SessionCompletedEvent;
import com.soupulsar.domain.exceptions.InvalidSessionStateException;
import com.soupulsar.domain.exceptions.SessionNotFoundException;
import com.soupulsar.domain.model.enums.SessionCancelledBy;
import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.ReviewRepository;
import com.soupulsar.domain.repository.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CompleteSessionUseCaseTest {

    private SecurityUtils securityUtils;
    private SessionRepository sessionRepository;
    private ReviewRepository reviewRepository;
    private ApplicationEventPublisher eventPublisher;
    private CompleteSessionUseCase useCase;

    private UUID specialistId;
    private UUID clientId;
    private UUID sessionId;

    @BeforeEach
    void setUp() {
        securityUtils = mock(SecurityUtils.class);
        sessionRepository = mock(SessionRepository.class);
        reviewRepository = mock(ReviewRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        useCase = new CompleteSessionUseCase(securityUtils, sessionRepository, reviewRepository, eventPublisher);

        specialistId = UUID.randomUUID();
        clientId = UUID.randomUUID();
        sessionId = UUID.randomUUID();
    }

    @Test
    void shouldCompleteSessionAndRequestReviewWhenNoPublishedReviewExists() {
        Session session = sessionWithStatus(SessionStatus.PENDING_COMPLETION);
        when(securityUtils.getCurrentUserId()).thenReturn(specialistId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(reviewRepository.existsPublishedByClientIdAndSpecialistId(clientId, specialistId)).thenReturn(false);

        SessionResponse response = useCase.execute(sessionId, new CompleteSessionRequest(SessionStatus.COMPLETED));

        assertEquals(SessionStatus.COMPLETED, response.status());
        assertEquals(SessionStatus.COMPLETED, session.getStatus());
        verify(sessionRepository).save(session);

        ArgumentCaptor<SessionCompletedEvent> captor = ArgumentCaptor.forClass(SessionCompletedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals(sessionId, captor.getValue().sessionId());
        assertEquals(clientId, captor.getValue().clientId());
    }

    @Test
    void shouldCompleteSessionWithoutRequestingReviewWhenPublishedReviewExists() {
        Session session = sessionWithStatus(SessionStatus.PENDING_COMPLETION);
        when(securityUtils.getCurrentUserId()).thenReturn(specialistId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(reviewRepository.existsPublishedByClientIdAndSpecialistId(clientId, specialistId)).thenReturn(true);

        useCase.execute(sessionId, new CompleteSessionRequest(SessionStatus.COMPLETED));

        assertEquals(SessionStatus.COMPLETED, session.getStatus());
        verify(sessionRepository).save(session);
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void shouldAutomaticallyCompleteConfirmedSessionAndRequestReviewWhenNoPublishedReviewExists() {
        Session session = sessionWithStatus(SessionStatus.CONFIRMED);
        LocalDateTime referenceTime = LocalDateTime.of(2026, 8, 1, 15, 0);
        when(sessionRepository.markAsCompletedIfConfirmed(sessionId, referenceTime)).thenReturn(true);
        when(reviewRepository.existsPublishedByClientIdAndSpecialistId(clientId, specialistId)).thenReturn(false);

        boolean updated = useCase.completeAutomatically(session, referenceTime);

        assertTrue(updated);
        verify(sessionRepository).markAsCompletedIfConfirmed(sessionId, referenceTime);
        ArgumentCaptor<SessionCompletedEvent> captor = ArgumentCaptor.forClass(SessionCompletedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals(sessionId, captor.getValue().sessionId());
        assertEquals(clientId, captor.getValue().clientId());
    }

    @Test
    void shouldNotNotifyOrProcessSessionWhenAutomaticCompletionUpdateFails() {
        Session session = sessionWithStatus(SessionStatus.CONFIRMED);
        LocalDateTime referenceTime = LocalDateTime.of(2026, 8, 1, 15, 0);
        when(sessionRepository.markAsCompletedIfConfirmed(sessionId, referenceTime)).thenReturn(false);

        boolean updated = useCase.completeAutomatically(session, referenceTime);

        assertFalse(updated);
        assertEquals(SessionStatus.CONFIRMED, session.getStatus());
        verify(sessionRepository).markAsCompletedIfConfirmed(sessionId, referenceTime);
        verifyNoInteractions(reviewRepository, eventPublisher);
    }

    @Test
    void shouldAutomaticallyCompleteWithoutRequestingReviewWhenPublishedReviewExists() {
        Session session = sessionWithStatus(SessionStatus.CONFIRMED);
        LocalDateTime referenceTime = LocalDateTime.of(2026, 8, 1, 15, 0);
        when(sessionRepository.markAsCompletedIfConfirmed(sessionId, referenceTime)).thenReturn(true);
        when(reviewRepository.existsPublishedByClientIdAndSpecialistId(clientId, specialistId)).thenReturn(true);

        assertTrue(useCase.completeAutomatically(session, referenceTime));

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldCancelSessionAndNotifyClientWithoutReviewRequest() {
        Session session = sessionWithStatus(SessionStatus.PENDING_COMPLETION);
        when(securityUtils.getCurrentUserId()).thenReturn(specialistId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));

        useCase.execute(sessionId, new CompleteSessionRequest(SessionStatus.CANCELLED));

        assertEquals(SessionStatus.CANCELLED, session.getStatus());
        verify(sessionRepository).save(session);
        verifyNoInteractions(reviewRepository);

        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        SessionCancelledEvent event = (SessionCancelledEvent) captor.getValue();
        assertEquals(SessionCancelledBy.SPECIALIST, event.cancelledBy());
        assertEquals(specialistId, event.cancelledByUserId());
        assertEquals(clientId, event.clientId());
    }

    @Test
    void shouldMarkSessionAsNoShowWithoutAnyNotification() {
        Session session = sessionWithStatus(SessionStatus.PENDING_COMPLETION);
        when(securityUtils.getCurrentUserId()).thenReturn(specialistId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));

        useCase.execute(sessionId, new CompleteSessionRequest(SessionStatus.NO_SHOW));

        assertEquals(SessionStatus.NO_SHOW, session.getStatus());
        verify(sessionRepository).save(session);
        verifyNoInteractions(reviewRepository);
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void shouldRejectWhenAuthenticatedUserIsNotTheSessionSpecialist() {
        Session session = sessionWithStatus(SessionStatus.PENDING_COMPLETION);
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));

        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(sessionId, new CompleteSessionRequest(SessionStatus.COMPLETED)));

        assertEquals(SessionStatus.PENDING_COMPLETION, session.getStatus());
        verify(sessionRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"AWAITING_PAYMENT", "CONFIRMED", "CANCELLED", "COMPLETED", "NO_SHOW"})
    void shouldRejectWhenSessionIsNotPendingCompletion(SessionStatus status) {
        Session session = sessionWithStatus(status);
        when(securityUtils.getCurrentUserId()).thenReturn(specialistId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));

        assertThrows(InvalidSessionStateException.class,
                () -> useCase.execute(sessionId, new CompleteSessionRequest(SessionStatus.COMPLETED)));

        assertEquals(status, session.getStatus());
        verify(sessionRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @ParameterizedTest
    @EnumSource(value = SessionStatus.class, names = {"AWAITING_PAYMENT", "CONFIRMED", "PENDING_COMPLETION"})
    void shouldRejectNotAllowedTargetStatus(SessionStatus targetStatus) {
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(sessionId, new CompleteSessionRequest(targetStatus)));

        verifyNoInteractions(sessionRepository, reviewRepository, eventPublisher);
    }

    @Test
    void shouldRejectNullStatus() {
        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(sessionId, new CompleteSessionRequest(null)));

        verifyNoInteractions(sessionRepository, reviewRepository, eventPublisher);
    }

    @Test
    void shouldThrowWhenSessionNotFound() {
        when(securityUtils.getCurrentUserId()).thenReturn(specialistId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.empty());

        assertThrows(SessionNotFoundException.class,
                () -> useCase.execute(sessionId, new CompleteSessionRequest(SessionStatus.COMPLETED)));
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    private Session sessionWithStatus(SessionStatus status) {
        LocalDateTime start = LocalDateTime.of(2026, 8, 1, 10, 0);
        return Session.restore(sessionId, specialistId, clientId, start, start.plusHours(1), status);
    }
}
