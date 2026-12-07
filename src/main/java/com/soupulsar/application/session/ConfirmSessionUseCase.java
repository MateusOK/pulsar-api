package com.soupulsar.application.session;

import com.soupulsar.domain.event.SessionConfirmedEvent;
import com.soupulsar.domain.exceptions.SessionNotFoundException;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.SessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@RequiredArgsConstructor
public class ConfirmSessionUseCase {

    private final SessionRepository sessionRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void execute(UUID sessionId) {
        Session session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new SessionNotFoundException(sessionId));

        session.confirmPayment();
        sessionRepository.save(session);
        eventPublisher.publishEvent(new SessionConfirmedEvent(session));
    }
}