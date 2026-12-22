package com.soupulsar.infrastructure.persistence.repository;

import com.soupulsar.infrastructure.persistence.entity.booking.ScheduleOccupancyEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface ScheduleOccupancyJpaRepository extends JpaRepository<ScheduleOccupancyEntity, UUID> {
    Optional<ScheduleOccupancyEntity> findByBookingAttemptId(UUID bookingAttemptId);
    Optional<ScheduleOccupancyEntity> findBySessionId(UUID sessionId);

    @Query("select o from ScheduleOccupancyEntity o where o.specialistId = :specialistId " +
            "and o.status in ('RESERVED', 'CONFIRMED') and o.startAt < :endAt and o.endAt > :startAt")
    List<ScheduleOccupancyEntity> findActiveOverlapping(@Param("specialistId") UUID specialistId,
                                                         @Param("startAt") java.time.LocalDateTime startAt,
                                                         @Param("endAt") java.time.LocalDateTime endAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ScheduleOccupancyEntity o where o.bookingAttemptId = :attemptId")
    Optional<ScheduleOccupancyEntity> findByBookingAttemptIdForUpdate(@Param("attemptId") UUID attemptId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ScheduleOccupancyEntity o where o.sessionId = :sessionId")
    Optional<ScheduleOccupancyEntity> findBySessionIdForUpdate(@Param("sessionId") UUID sessionId);
}
