package com.soupulsar.domain.event;

import com.soupulsar.domain.model.enums.SessionCancelledBy;
import com.soupulsar.domain.model.session.Session;

import java.time.LocalDateTime;
import java.util.UUID;

public record SessionCancelledEvent(
        UUID sessionId,
        UUID specialistId,
        UUID clientId,
        UUID cancelledByUserId,
        SessionCancelledBy cancelledBy,
        LocalDateTime startAt
) {
    public SessionCancelledEvent(Session session, UUID cancelledByUserId, SessionCancelledBy cancelledBy) {
        this(
                session.getSessionId(),
                session.getSpecialistId(),
                session.getClientId(),
                cancelledByUserId,
                cancelledBy,
                session.getStartAt()
        );
    }
}
