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
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@RequiredArgsConstructor
public class CompleteSessionUseCase {

    private final SecurityUtils securityUtils;
    private final SessionRepository sessionRepository;
    private final ReviewRepository reviewRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public SessionResponse execute(UUID sessionId, CompleteSessionRequest request) {
        if (sessionId == null) {
            throw new IllegalArgumentException("Session ID cannot be null.");
        }
        if (request == null || request.status() == null) {
            throw new IllegalArgumentException("Completion status cannot be null.");
        }

        SessionStatus targetStatus = request.status();
        if (targetStatus != SessionStatus.COMPLETED
                && targetStatus != SessionStatus.CANCELLED
                && targetStatus != SessionStatus.NO_SHOW) {
            throw new IllegalArgumentException(
                    "Invalid completion status: " + targetStatus + ". Allowed values are COMPLETED, CANCELLED, NO_SHOW."
            );
        }

        UUID specialistId = securityUtils.getCurrentUserId();

        Session session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new SessionNotFoundException(sessionId));

        if (!session.getSpecialistId().equals(specialistId)) {
            throw new IllegalArgumentException("You are not authorized to complete this session.");
        }

        if (!session.isPendingCompletion()) {
            throw new InvalidSessionStateException(
                    "Session must be PENDING_COMPLETION to report outcome. Current status: " + session.getStatus()
            );
        }

        switch (targetStatus) {
            case COMPLETED -> {
                session.completeSession();
                sessionRepository.save(session);
                publishReviewRequestIfNeeded(session);
            }
            case CANCELLED -> {
                session.cancelPendingCompletion();
                sessionRepository.save(session);
                eventPublisher.publishEvent(
                        new SessionCancelledEvent(session, specialistId, SessionCancelledBy.SPECIALIST)
                );
            }
            case NO_SHOW -> {
                session.markAsNoShow();
                sessionRepository.save(session);
            }
            default -> throw new IllegalArgumentException("Unsupported completion status: " + targetStatus);
        }

        return new SessionResponse(session);
    }

    @Transactional
    public boolean completeAutomatically(Session session, LocalDateTime referenceTime) {
        boolean updated = sessionRepository.markAsCompletedIfConfirmed(session.getSessionId(), referenceTime);
        if (updated) {
            publishReviewRequestIfNeeded(session);
        }
        return updated;
    }

    private void publishReviewRequestIfNeeded(Session session) {
        boolean hasPublishedReview = reviewRepository.existsPublishedByClientIdAndSpecialistId(
                session.getClientId(),
                session.getSpecialistId()
        );
        if (!hasPublishedReview) {
            eventPublisher.publishEvent(new SessionCompletedEvent(session));
        }
    }
}