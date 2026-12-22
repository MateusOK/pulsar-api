package com.soupulsar.infrastructure.persistence.repository;

import com.soupulsar.infrastructure.persistence.entity.booking.BookingAttemptEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.time.Instant;
import java.util.UUID;

public interface BookingAttemptJpaRepository extends JpaRepository<BookingAttemptEntity, UUID> {
    Optional<BookingAttemptEntity> findByClientIdAndIdempotencyKey(UUID clientId, String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BookingAttemptEntity b where b.id = :id")
    Optional<BookingAttemptEntity> findByIdForUpdate(@Param("id") UUID id);

    @Query(value = "SELECT * FROM booking_attempts WHERE status = 'PENDING_PAYMENT' AND expires_at <= :now ORDER BY expires_at LIMIT 1 FOR UPDATE SKIP LOCKED", nativeQuery = true)
    Optional<BookingAttemptEntity> findNextExpiredForUpdate(@Param("now") Instant now);
}
