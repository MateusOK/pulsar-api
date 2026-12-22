package com.soupulsar.application.booking;

import com.soupulsar.infrastructure.persistence.entity.payment.PaymentCompensationJobEntity;
import com.soupulsar.infrastructure.persistence.repository.PaymentCompensationJobJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentCompensationJobService {
    private final PaymentCompensationJobJpaRepository repository;
    private final Clock clock;

    @Transactional
    public Optional<PaymentCompensationJobEntity> claim() {
        var result = repository.claimNext();
        result.ifPresent(job -> {
            job.setStatus("PROCESSING"); job.setAttempts(job.getAttempts() + 1);
            job.setLeaseToken(UUID.randomUUID()); job.setLockedUntil(clock.instant().plus(Duration.ofMinutes(3)));
            job.setUpdatedAt(clock.instant());
        });
        return result;
    }

    @Transactional
    public void finish(UUID id, UUID token, String error) {
        var job = repository.findByIdForUpdate(id).orElseThrow();
        if (!token.equals(job.getLeaseToken())) return;
        if (error == null) job.setStatus("SUCCEEDED");
        else {
            job.setStatus("PROCESSING_UNKNOWN");
            job.setAvailableAt(clock.instant().plus(Duration.ofMinutes(Math.min(10, job.getAttempts()))));
            job.setLastError(error);
        }
        job.setLeaseToken(null); job.setLockedUntil(null); job.setUpdatedAt(clock.instant());
    }
}
