package com.soupulsar.application.booking;

import com.soupulsar.domain.model.enums.BookingAttemptStatus;
import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.infrastructure.persistence.entity.payment.PaymentCompensationJobEntity;
import com.soupulsar.infrastructure.persistence.repository.BookingAttemptJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.PaymentCompensationJobJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.PaymentProcessingJobJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BookingExpirationService {
    private final BookingAttemptJpaRepository attempts;
    private final PaymentRepository payments;
    private final ScheduleOccupancyJpaRepository occupancies;
    private final PaymentCompensationJobJpaRepository compensations;
    private final PaymentProcessingJobJpaRepository processingJobs;
    private final Clock clock;

    @Transactional
    public boolean expireNext() {
        Optional<com.soupulsar.infrastructure.persistence.entity.booking.BookingAttemptEntity> next = attempts.findNextExpiredForUpdate(clock.instant());
        if (next.isEmpty()) return false;
        var attempt = next.get();
        var payment = payments.findByBookingAttemptId(attempt.getId())
                .flatMap(value -> payments.findByIdForUpdate(value.getId())).orElseThrow();
        var occupancy = occupancies.findByBookingAttemptIdForUpdate(attempt.getId()).orElseThrow();
        if (attempt.getStatus() != BookingAttemptStatus.PENDING_PAYMENT || !"RESERVED".equals(occupancy.getStatus())) return true;

        if (payment.getPaymentStatus() == PaymentStatus.CREATED || payment.getPaymentStatus() == PaymentStatus.PENDING
                || payment.getPaymentStatus() == PaymentStatus.OVERDUE) {
            payment.markCancelled();
            payments.save(payment);
        }
        attempt.setStatus(BookingAttemptStatus.EXPIRED);
        occupancy.setStatus("EXPIRED");
        processingJobs.findByPaymentIdForUpdate(payment.getId()).ifPresent(job -> {
            if ("QUEUED".equals(job.getStatus()) || "PROCESSING_UNKNOWN".equals(job.getStatus())) {
                job.setStatus("FAILED");
                job.setLastError("Booking attempt expired");
                job.setUpdatedAt(clock.instant());
            }
        });
        enqueueCompensation(payment.getId(), attempt.getExpiresAt());
        return true;
    }

    /** Release a reservation immediately when Asaas definitively rejected charge creation. */
    @Transactional
    public void cancelAfterDefinitivePaymentFailure(UUID paymentId) {
        var unlockedPayment = payments.findById(paymentId).orElseThrow();
        UUID attemptId = unlockedPayment.getBookingAttemptId();
        if (attemptId == null) return;
        var attempt = attempts.findByIdForUpdate(attemptId).orElseThrow();
        var payment = payments.findByIdForUpdate(paymentId).orElseThrow();
        var occupancy = occupancies.findByBookingAttemptIdForUpdate(attemptId).orElseThrow();
        if (payment.getPaymentStatus() != PaymentStatus.FAILED
                || attempt.getStatus() != BookingAttemptStatus.PENDING_PAYMENT
                || !"RESERVED".equals(occupancy.getStatus())) return;
        attempt.setStatus(BookingAttemptStatus.CANCELLED);
        occupancy.setStatus("CANCELLED");
    }

    private void enqueueCompensation(UUID paymentId, java.time.Instant expiresAt) {
        if (compensations.findByPaymentId(paymentId).isPresent()) return;
        var now = clock.instant();
        PaymentCompensationJobEntity job = new PaymentCompensationJobEntity();
        job.setId(UUID.randomUUID()); job.setPaymentId(paymentId); job.setStatus("QUEUED");
        job.setAttempts(0);
        java.time.Instant compensationAt = expiresAt.plus(java.time.Duration.ofMinutes(5));
        job.setAvailableAt(compensationAt.isAfter(now) ? compensationAt : now);
        job.setCreatedAt(now); job.setUpdatedAt(now);
        compensations.save(job);
    }
}
