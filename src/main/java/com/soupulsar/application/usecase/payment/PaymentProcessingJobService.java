package com.soupulsar.application.usecase.payment;

import com.soupulsar.infrastructure.persistence.entity.payment.PaymentProcessingJobEntity;
import com.soupulsar.infrastructure.persistence.repository.PaymentProcessingJobJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentProcessingJobService {
    private final PaymentProcessingJobJpaRepository repository;
    private final Clock clock;
    @Value("${app.payment.manual-review-after-attempts:10}")
    private int manualReviewAfterAttempts = 10;

    @Transactional
    public Optional<PaymentProcessingJobEntity> claim() {
        Optional<PaymentProcessingJobEntity> next = repository.claimNext();
        next.ifPresent(job -> {
            job.setStatus("PROCESSING");
            job.setAttempts(job.getAttempts() + 1);
            job.setLeaseToken(UUID.randomUUID());
            job.setLockedUntil(clock.instant().plus(Duration.ofMinutes(3)));
            job.setUpdatedAt(clock.instant());
        });
        return next;
    }

    @Transactional
    public boolean complete(UUID id, UUID leaseToken) {
        var job = repository.findByIdForUpdate(id).orElseThrow();
        if (!leaseToken.equals(job.getLeaseToken())) return false;
        job.setStatus("SUCCEEDED");
        job.setLockedUntil(null);
        job.setLeaseToken(null);
        job.setUpdatedAt(clock.instant());
        return true;
    }

    @Transactional
    public boolean retry(UUID id, UUID leaseToken, String error) {
        var job = repository.findByIdForUpdate(id).orElseThrow();
        if (!leaseToken.equals(job.getLeaseToken())) return false;
        job.setStatus("PROCESSING_UNKNOWN");
        job.setLockedUntil(null);
        job.setLeaseToken(null);
        job.setLastError(error);
        if (job.getAttempts() >= manualReviewAfterAttempts) {
            job.setStatus("MANUAL_REVIEW");
            job.setAvailableAt(clock.instant());
        } else {
            job.setStatus("PROCESSING_UNKNOWN");
            job.setAvailableAt(clock.instant().plus(Duration.ofMinutes(Math.min(job.getAttempts(), 10))));
        }
        job.setUpdatedAt(clock.instant());
        return true;
    }

    @Transactional
    public boolean fail(UUID id, UUID leaseToken, String error) {
        var job = repository.findByIdForUpdate(id).orElseThrow();
        if (!leaseToken.equals(job.getLeaseToken())) return false;
        job.setStatus("FAILED");
        job.setLockedUntil(null);
        job.setLeaseToken(null);
        job.setLastError(error);
        job.setUpdatedAt(clock.instant());
        return true;
    }
}
