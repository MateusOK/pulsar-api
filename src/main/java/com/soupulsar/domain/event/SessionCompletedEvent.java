package com.soupulsar.domain.event;

import com.soupulsar.domain.model.session.Session;

import java.time.LocalDateTime;
import java.util.UUID;

public record SessionCompletedEvent(
        UUID sessionId,
        UUID specialistId,
        UUID clientId,
        LocalDateTime startAt,
        LocalDateTime endAt
) {
    public SessionCompletedEvent(Session session) {
        this(
                session.getSessionId(),
                session.getSpecialistId(),
                session.getClientId(),
                session.getStartAt(),
                session.getEndAt()
        );
    }
}
