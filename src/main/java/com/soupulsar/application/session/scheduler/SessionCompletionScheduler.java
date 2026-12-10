package com.soupulsar.application.session.scheduler;

import com.soupulsar.application.session.CompleteSessionUseCase;
import com.soupulsar.application.session.RequestSessionCompletionUseCase;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.SessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class SessionCompletionScheduler {

    private final SessionRepository sessionRepository;
    private final RequestSessionCompletionUseCase requestSessionCompletionUseCase;
    private final CompleteSessionUseCase completeSessionUseCase;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${app.scheduling.session-completion-delay-ms:300000}")
    public void processEndedSessions() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Session> endedSessions = sessionRepository.findConfirmedSessionsEndedBefore(now);

        for (Session session : endedSessions) {
            try {
                completeSessionUseCase.completeAutomatically(session, now);
            } catch (Exception e) {
                log.error("Failed to transition session {} to COMPLETED", session.getSessionId(), e);
            }
        }
    }

    private void requestPendingCompletion(List<Session> endedSessions, LocalDateTime now) {
        for (Session session : endedSessions) {
            try {
                requestSessionCompletionUseCase.execute(session, now);
            } catch (Exception e) {
                log.error("Failed to transition session {} to PENDING_COMPLETION", session.getSessionId(), e);
            }
        }
    }
}
