package com.soupulsar.infrastructure.persistence.repository;

import com.soupulsar.infrastructure.persistence.entity.payment.PaymentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;
import java.time.Instant;

public interface PaymentJpaRepository extends JpaRepository<PaymentEntity, UUID> {

    Optional<PaymentEntity> findByExternalPaymentId(String externalPaymentId);
    Optional<PaymentEntity> findBySessionId(UUID sessionId);
    Optional<PaymentEntity> findByBookingAttemptId(UUID bookingAttemptId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentEntity p where p.id = :id")
    Optional<PaymentEntity> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentEntity p where p.externalPaymentId = :externalId")
    Optional<PaymentEntity> findByExternalPaymentIdForUpdate(@Param("externalId") String externalId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE payments SET external_creation_may_have_started_at = :startedAt " +
            "WHERE id = :paymentId AND external_creation_may_have_started_at IS NULL AND payment_status = 'CREATED'",
            nativeQuery = true)
    int markExternalCreationMayHaveStarted(@Param("paymentId") UUID paymentId, @Param("startedAt") Instant startedAt);

}
