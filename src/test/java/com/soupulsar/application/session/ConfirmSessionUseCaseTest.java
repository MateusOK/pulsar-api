package com.soupulsar.application.session;

import com.soupulsar.domain.event.SessionConfirmedEvent;
import com.soupulsar.domain.exceptions.InvalidSessionStateException;
import com.soupulsar.domain.exceptions.SessionNotFoundException;
import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConfirmSessionUseCaseTest {

    private SessionRepository sessionRepository;
    private ApplicationEventPublisher eventPublisher;
    private ConfirmSessionUseCase useCase;

    @BeforeEach
    void setUp() {
        sessionRepository = mock(SessionRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        useCase = new ConfirmSessionUseCase(sessionRepository, eventPublisher);
    }

    @Test
    void shouldConfirmSessionAndPublishConfirmedEvent() {
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.of(2026, 8, 1, 10, 0);
        Session session = Session.restore(sessionId, specialistId, clientId, start, start.plusHours(1), SessionStatus.AWAITING_PAYMENT);

        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));

        useCase.execute(sessionId);

        assertEquals(SessionStatus.CONFIRMED, session.getStatus());
        verify(sessionRepository).save(session);

        ArgumentCaptor<SessionConfirmedEvent> captor = ArgumentCaptor.forClass(SessionConfirmedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        SessionConfirmedEvent event = captor.getValue();
        assertEquals(sessionId, event.sessionId());
        assertEquals(specialistId, event.specialistId());
        assertEquals(clientId, event.clientId());
        assertEquals(start, event.startAt());
    }

    @Test
    void shouldNotPublishEventWhenSessionIsNotAwaitingPayment() {
        UUID sessionId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.of(2026, 8, 1, 10, 0);
        Session session = Session.restore(sessionId, UUID.randomUUID(), UUID.randomUUID(), start, start.plusHours(1), SessionStatus.CONFIRMED);

        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));

        assertThrows(InvalidSessionStateException.class, () -> useCase.execute(sessionId));
        verify(sessionRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void shouldThrowWhenSessionNotFound() {
        UUID sessionId = UUID.randomUUID();
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.empty());

        assertThrows(SessionNotFoundException.class, () -> useCase.execute(sessionId));
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }
}
