package com.soupulsar.domain.event;

import com.soupulsar.domain.model.session.Session;

import java.time.LocalDateTime;
import java.util.UUID;

public record SessionRescheduledEvent(
        UUID sessionId,
        UUID specialistId,
        UUID clientId,
        LocalDateTime previousStartAt,
        LocalDateTime newStartAt,
        LocalDateTime newEndAt
) {
    public SessionRescheduledEvent(Session session, LocalDateTime previousStartAt) {
        this(
                session.getSessionId(),
                session.getSpecialistId(),
                session.getClientId(),
                previousStartAt,
                session.getStartAt(),
                session.getEndAt()
        );
    }
}
