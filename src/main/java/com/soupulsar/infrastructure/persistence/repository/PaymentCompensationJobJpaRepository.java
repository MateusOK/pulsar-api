package com.soupulsar.infrastructure.persistence.repository;

import com.soupulsar.infrastructure.persistence.entity.payment.PaymentCompensationJobEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PaymentCompensationJobJpaRepository extends JpaRepository<PaymentCompensationJobEntity, UUID> {
    Optional<PaymentCompensationJobEntity> findByPaymentId(UUID paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from PaymentCompensationJobEntity j where j.paymentId = :paymentId")
    Optional<PaymentCompensationJobEntity> findByPaymentIdForUpdate(@Param("paymentId") UUID paymentId);
    @Query(value = "SELECT * FROM payment_compensation_jobs WHERE ((status IN ('QUEUED','PROCESSING_UNKNOWN') AND available_at <= CURRENT_TIMESTAMP) OR (status = 'PROCESSING' AND locked_until <= CURRENT_TIMESTAMP)) ORDER BY available_at, created_at LIMIT 1 FOR UPDATE SKIP LOCKED", nativeQuery = true)
    Optional<PaymentCompensationJobEntity> claimNext();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from PaymentCompensationJobEntity j where j.id = :id")
    Optional<PaymentCompensationJobEntity> findByIdForUpdate(@Param("id") UUID id);
}
