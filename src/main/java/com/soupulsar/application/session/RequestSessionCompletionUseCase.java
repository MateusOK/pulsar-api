package com.soupulsar.application.session;

import com.soupulsar.domain.event.SessionCompletionRequestedEvent;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.SessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@RequiredArgsConstructor
public class RequestSessionCompletionUseCase {

    private final SessionRepository sessionRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public boolean execute(Session session, LocalDateTime referenceTime) {
        boolean updated = sessionRepository.markAsPendingCompletionIfConfirmed(
                session.getSessionId(),
                referenceTime
        );
        if (updated) {
            eventPublisher.publishEvent(new SessionCompletionRequestedEvent(session));
        }
        return updated;
    }
}
