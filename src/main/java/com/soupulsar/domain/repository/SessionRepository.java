package com.soupulsar.domain.repository;

import com.soupulsar.application.specialist.calendar.CalendarSessionResponse;
import com.soupulsar.application.specialist.shared.daterange.DateRange;
import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

public interface SessionRepository {

    Map<UUID, Long> countCompletedSessionsBySpecialistIds(List<UUID> specialistIds);

    Long countCompletedSessionsBySpecialistId(UUID specialistId);

    List<Session> findBySpecialistIdAndDate(UUID specialistId, LocalDate date);

    Session save(Session session);
    Session saveAndFlush(Session session);

    Optional<Session> findBySessionId(UUID sessionId);

    boolean existsOverlappingSessions(UUID specialistId, LocalDateTime startAt, LocalDateTime endAt, UUID sessionId);

    Optional<Session> findNextSession(UUID specialistId, LocalDateTime currentDateTime);

    Optional<Session> findNextClientSession(UUID clientId, LocalDateTime currentDateTime);

    List<Session> findByClientId(UUID clientId);

    Long countSessionsByStatus(UUID specialistId, Collection<SessionStatus> statuses, LocalDateTime startAt, LocalDateTime endAt);

    List<Session> findBySpecialistIdAndPeriod(UUID specialistId, DateRange period);

    List<CalendarSessionResponse> findCalendarSessions(UUID specialistId, DateRange period);

    Optional<Session> findBySessionIdAndSpecialistId(UUID sessionId, UUID specialistId);

    long countConflictingFutureSessionsForAvailability(UUID specialistId, DayOfWeek dayOfWeek, LocalTime startAt, LocalTime endAt);
    long countConflictingFutureSessionsForAvailabilityBlocks(UUID specialistId,LocalDateTime startAt, LocalDateTime endAt);

    boolean existsCompletedSessionByClientIdAndSpecialistId(UUID clientId, UUID specialistId);

    List<Session> findConfirmedSessionsEndedBefore(LocalDateTime referenceTime);

    boolean markAsPendingCompletionIfConfirmed(UUID sessionId, LocalDateTime referenceTime);

    boolean markAsCompletedIfConfirmed(UUID sessionId, LocalDateTime referenceTime);
}
