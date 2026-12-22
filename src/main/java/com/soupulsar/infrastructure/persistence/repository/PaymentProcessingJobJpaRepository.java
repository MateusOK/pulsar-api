package com.soupulsar.infrastructure.persistence.repository;

import com.soupulsar.infrastructure.persistence.entity.payment.PaymentProcessingJobEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

import java.util.UUID;

public interface PaymentProcessingJobJpaRepository extends JpaRepository<PaymentProcessingJobEntity, UUID> {
    java.util.List<PaymentProcessingJobEntity> findByStatusOrderByUpdatedAtAsc(String status);

    @Query(value = "SELECT * FROM payment_processing_jobs WHERE ((status IN ('QUEUED','PROCESSING_UNKNOWN') AND available_at <= CURRENT_TIMESTAMP) OR (status = 'PROCESSING' AND locked_until <= CURRENT_TIMESTAMP)) ORDER BY available_at, created_at LIMIT 1 FOR UPDATE SKIP LOCKED", nativeQuery = true)
    Optional<PaymentProcessingJobEntity> claimNext();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from PaymentProcessingJobEntity j where j.id = :id")
    Optional<PaymentProcessingJobEntity> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from PaymentProcessingJobEntity j where j.paymentId = :paymentId")
    Optional<PaymentProcessingJobEntity> findByPaymentIdForUpdate(@Param("paymentId") UUID paymentId);

    Optional<PaymentProcessingJobEntity> findByPaymentId(UUID paymentId);
}
