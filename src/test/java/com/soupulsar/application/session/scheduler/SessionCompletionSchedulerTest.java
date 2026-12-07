package com.soupulsar.application.session.scheduler;

import com.soupulsar.application.session.RequestSessionCompletionUseCase;
import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SessionCompletionSchedulerTest {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 8, 1, 15, 0);

    private SessionRepository sessionRepository;
    private RequestSessionCompletionUseCase requestSessionCompletionUseCase;
    private SessionCompletionScheduler scheduler;

    @BeforeEach
    void setUp() {
        sessionRepository = mock(SessionRepository.class);
        requestSessionCompletionUseCase = mock(RequestSessionCompletionUseCase.class);
        Clock clock = Clock.fixed(NOW.atZone(SAO_PAULO).toInstant(), SAO_PAULO);
        scheduler = new SessionCompletionScheduler(sessionRepository, requestSessionCompletionUseCase, clock);
    }

    @Test
    void shouldQueryUsingClockTimeAndRequestCompletionForEachEndedSession() {
        Session first = confirmedSession(NOW.minusHours(2));
        Session second = confirmedSession(NOW.minusHours(1));
        when(sessionRepository.findConfirmedSessionsEndedBefore(NOW)).thenReturn(List.of(first, second));

        scheduler.processEndedSessions();

        verify(sessionRepository).findConfirmedSessionsEndedBefore(NOW);
        verify(requestSessionCompletionUseCase).execute(first, NOW);
        verify(requestSessionCompletionUseCase).execute(second, NOW);
    }

    @Test
    void shouldDoNothingWhenThereAreNoEndedSessions() {
        when(sessionRepository.findConfirmedSessionsEndedBefore(NOW)).thenReturn(List.of());

        scheduler.processEndedSessions();

        verify(requestSessionCompletionUseCase, never()).execute(any(), any());
    }

    @Test
    void shouldContinueProcessingWhenOneSessionFails() {
        Session failing = confirmedSession(NOW.minusHours(2));
        Session succeeding = confirmedSession(NOW.minusHours(1));
        when(sessionRepository.findConfirmedSessionsEndedBefore(NOW)).thenReturn(List.of(failing, succeeding));
        when(requestSessionCompletionUseCase.execute(failing, NOW)).thenThrow(new RuntimeException("db error"));

        scheduler.processEndedSessions();

        verify(requestSessionCompletionUseCase).execute(failing, NOW);
        verify(requestSessionCompletionUseCase).execute(succeeding, NOW);
    }

    private Session confirmedSession(LocalDateTime start) {
        return Session.restore(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), start, start.plusMinutes(50), SessionStatus.CONFIRMED);
    }
}
