package com.soupulsar.infrastructure.persistence.repository.impl;

import com.soupulsar.application.specialist.calendar.CalendarSessionResponse;
import com.soupulsar.application.specialist.shared.daterange.DateRange;
import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.infrastructure.persistence.repository.SessionJpaRepository;
import com.soupulsar.infrastructure.persistence.entity.session.SessionEntity;
import com.soupulsar.infrastructure.persistence.mapper.SessionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Repository
public class SessionRepositoryImpl implements SessionRepository {

    private final SessionJpaRepository jpaRepository;

    @Override
    public Map<UUID, Long> countCompletedSessionsBySpecialistIds(List<UUID> specialistIds) {
        if (specialistIds == null || specialistIds.isEmpty()) return Collections.emptyMap();

        List<Object[]> results = jpaRepository.countCompletedSessionsBySpecialistIds(specialistIds);

        return results.stream().collect(Collectors.toMap(
                row -> (UUID) row[0],
                row -> (Long) row[1]
        ));
    }

    @Override
    public Long countCompletedSessionsBySpecialistId(UUID specialistId) {
        if (specialistId == null) return 0L;

        return jpaRepository.countCompletedSessionsBySpecialistId(specialistId);
    }

    @Override
    public List<Session> findBySpecialistIdAndDate(UUID specialistId, LocalDate date) {
        if (specialistId == null) return Collections.emptyList();

        return jpaRepository.findBySpecialistIdAndDate(specialistId, date)
                .stream()
                .map(SessionMapper::toModel)
                .toList();
    }

    @Override
    public Session save(Session session) {
        SessionEntity entity = SessionMapper.toEntity(session);
        SessionEntity saved = jpaRepository.save(entity);
        return SessionMapper.toModel(saved);
    }

    @Override
    public Session saveAndFlush(Session session) {
        SessionEntity entity = SessionMapper.toEntity(session);
        SessionEntity saved = jpaRepository.saveAndFlush(entity);
        return SessionMapper.toModel(saved);
    }


    @Override
    public Optional<Session> findBySessionId(UUID sessionId) {
        return jpaRepository.findBySessionId(sessionId)
                .map(SessionMapper::toModel);
    }

    @Override
    public boolean existsOverlappingSessions(UUID specialistId, LocalDateTime startAt, LocalDateTime endAt, UUID sessionId) {
        return jpaRepository.existsOverlappingSessions(specialistId, startAt, endAt, sessionId);
    }

    @Override
    public Optional<Session> findNextSession(UUID specialistId, LocalDateTime currentDateTime) {
        return jpaRepository.findFirstBySpecialistIdAndStatusAndStartAtGreaterThanEqualOrderByStartAtAsc(specialistId, SessionStatus.CONFIRMED, currentDateTime)
                .map(SessionMapper::toModel);
    }

    @Override
    public Optional<Session> findNextClientSession(UUID clientId, LocalDateTime currentDateTime) {
        return jpaRepository.findFirstByClientIdAndStatusAndStartAtGreaterThanEqualOrderByStartAtAsc(clientId, SessionStatus.CONFIRMED, currentDateTime)
                .map(SessionMapper::toModel);
    }

    @Override
    public List<Session> findByClientId(UUID clientId) {
        return jpaRepository.findByClientIdOrderByStartAtAsc(clientId)
                .stream()
                .map(SessionMapper::toModel)
                .toList();
    }

    @Override
    public Long countSessionsByStatus(UUID specialistId, Collection<SessionStatus> statuses, LocalDateTime startAt, LocalDateTime endAt) {
        return jpaRepository.countBySpecialistIdAndStatusInAndStartAtBetween(specialistId, List.copyOf(statuses), startAt, endAt);
    }

    @Override
    public List<Session> findBySpecialistIdAndPeriod(UUID specialistId, DateRange dateRange) {
        return jpaRepository.findBySpecialistIdAndStartAtBetweenOrderByStartAtAsc(specialistId, dateRange.start(), dateRange.end())
                .stream()
                .map(SessionMapper::toModel)
                .toList();
    }

    @Override
    public List<CalendarSessionResponse> findCalendarSessions(UUID specialistId, DateRange period) {
        return jpaRepository.findCalendarSessions(specialistId, period.start(), period.end());
    }

    @Override
    public Optional<Session> findBySessionIdAndSpecialistId(UUID sessionId, UUID specialistId) {
        return jpaRepository.findBySessionIdAndSpecialistId(sessionId, specialistId)
                .map(SessionMapper::toModel);
    }

    @Override
    public long countConflictingFutureSessionsForAvailability(UUID specialistId, DayOfWeek dayOfWeek, LocalTime startAt, LocalTime endAt) {
        return jpaRepository.countConflictingFutureSessionsForAvailability(specialistId, dayOfWeek, startAt, endAt);
    }

    @Override
    public long countConflictingFutureSessionsForAvailabilityBlocks(UUID specialistId, LocalDateTime startAt, LocalDateTime endAt) {
        return jpaRepository.countConflictingFutureSessionsForAvailabilityBlocks(specialistId, startAt, endAt);
    }

    @Override
    public boolean existsCompletedSessionByClientIdAndSpecialistId(UUID clientId, UUID specialistId) {
        if (clientId == null || specialistId == null) {
            return false;
        }
        return jpaRepository.existsByClientIdAndSpecialistIdAndStatus(clientId, specialistId, SessionStatus.COMPLETED);
    }

    @Override
    public List<Session> findConfirmedSessionsEndedBefore(LocalDateTime referenceTime) {
        return jpaRepository.findByStatusAndEndAtLessThanEqual(SessionStatus.CONFIRMED, referenceTime)
                .stream()
                .map(SessionMapper::toModel)
                .toList();
    }

    @Override
    public boolean markAsPendingCompletionIfConfirmed(UUID sessionId, LocalDateTime referenceTime) {
        return jpaRepository.updateStatusIfMatchesAndEndedBefore(
                sessionId,
                SessionStatus.CONFIRMED,
                SessionStatus.PENDING_COMPLETION,
                referenceTime
        ) == 1;
    }

    @Override
    public boolean markAsCompletedIfConfirmed(UUID sessionId, LocalDateTime referenceTime) {
        return jpaRepository.updateStatusIfMatchesAndEndedBefore(
                sessionId,
                SessionStatus.CONFIRMED,
                SessionStatus.COMPLETED,
                referenceTime
        ) == 1;
    }
}