package com.soupulsar.application.session;

import com.soupulsar.domain.event.SessionCompletionRequestedEvent;
import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RequestSessionCompletionUseCaseTest {

    private SessionRepository sessionRepository;
    private ApplicationEventPublisher eventPublisher;
    private RequestSessionCompletionUseCase useCase;

    @BeforeEach
    void setUp() {
        sessionRepository = mock(SessionRepository.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        useCase = new RequestSessionCompletionUseCase(sessionRepository, eventPublisher);
    }

    @Test
    void shouldPublishCompletionRequestedEventWhenConditionalUpdateSucceeds() {
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.of(2026, 8, 1, 10, 0);
        LocalDateTime now = start.plusHours(2);
        Session session = Session.restore(sessionId, specialistId, clientId, start, start.plusHours(1), SessionStatus.CONFIRMED);

        when(sessionRepository.markAsPendingCompletionIfConfirmed(sessionId, now)).thenReturn(true);

        boolean result = useCase.execute(session, now);

        assertTrue(result);
        verify(sessionRepository).markAsPendingCompletionIfConfirmed(sessionId, now);

        ArgumentCaptor<SessionCompletionRequestedEvent> captor = ArgumentCaptor.forClass(SessionCompletionRequestedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        SessionCompletionRequestedEvent event = captor.getValue();
        assertEquals(sessionId, event.sessionId());
        assertEquals(specialistId, event.specialistId());
        assertEquals(clientId, event.clientId());
    }

    @Test
    void shouldNotPublishEventWhenStatusChangedConcurrently() {
        UUID sessionId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.of(2026, 8, 1, 10, 0);
        LocalDateTime now = start.plusHours(2);
        Session session = Session.restore(sessionId, UUID.randomUUID(), UUID.randomUUID(), start, start.plusHours(1), SessionStatus.CONFIRMED);

        when(sessionRepository.markAsPendingCompletionIfConfirmed(sessionId, now)).thenReturn(false);

        boolean result = useCase.execute(session, now);

        assertFalse(result);
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }
}
