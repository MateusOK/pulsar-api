package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.model.enums.BookingAttemptStatus;
import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.model.enums.UserRole;
import com.soupulsar.domain.model.enums.UserStatus;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.infrastructure.persistence.entity.payment.PaymentProcessingJobEntity;
import com.soupulsar.infrastructure.persistence.entity.payment.PaymentProcessingJobReviewEntity;
import com.soupulsar.infrastructure.persistence.repository.BookingAttemptJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.PaymentProcessingJobJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.PaymentProcessingJobReviewJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.PaymentCompensationJobJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentProcessingManualReviewService {
    private final PaymentProcessingJobJpaRepository jobs;
    private final PaymentProcessingJobReviewJpaRepository reviews;
    private final PaymentCompensationJobJpaRepository compensations;
    private final PaymentRepository payments;
    private final BookingAttemptJpaRepository attempts;
    private final ScheduleOccupancyJpaRepository occupancies;
    private final SecurityUtils securityUtils;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<PaymentProcessingManualReviewResponse> list() {
        requireAdmin();
        return jobs.findByStatusOrderByUpdatedAtAsc("MANUAL_REVIEW").stream()
                .map(job -> response(job, payments.findById(job.getPaymentId()).orElseThrow()))
                .toList();
    }

    @Transactional
    public PaymentProcessingManualReviewResolutionResponse resolve(
            UUID jobId, PaymentProcessingManualReviewRequest request) {
        User admin = requireAdmin();

        // Acquire domain locks in the same order as expiration: attempt, payment,
        // occupancy, then job. This prevents a reviewer racing the expiry worker.
        PaymentProcessingJobEntity observedJob = jobs.findById(jobId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment job not found"));
        Payment observedPayment = payments.findById(observedJob.getPaymentId()).orElseThrow();
        var attempt = observedPayment.getBookingAttemptId() == null ? null
                : attempts.findByIdForUpdate(observedPayment.getBookingAttemptId())
                        .orElseThrow(() -> new IllegalStateException("Payment booking attempt is missing"));
        Payment payment = payments.findByIdForUpdate(observedPayment.getId()).orElseThrow();
        var occupancy = attempt == null ? null : occupancies.findByBookingAttemptIdForUpdate(attempt.getId()).orElse(null);
        PaymentProcessingJobEntity job = jobs.findByIdForUpdate(jobId).orElseThrow();
        if (!"MANUAL_REVIEW".equals(job.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment job is no longer awaiting manual review");
        }

        switch (request.action()) {
            case RETRY_RECONCILIATION -> {
                job.setStatus("PROCESSING_UNKNOWN");
                job.setAttempts(0);
                job.setAvailableAt(clock.instant());
            }
            case CONFIRM_NO_CHARGE_AND_CLOSE -> {
                if (payment.getPaymentStatus() == PaymentStatus.PAID
                        || payment.getPaymentStatus() == PaymentStatus.REFUND_PENDING
                        || payment.getPaymentStatus() == PaymentStatus.REFUNDED) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "A paid payment cannot be closed as having no charge");
                }
                if (attempt != null && attempt.getStatus() == BookingAttemptStatus.PENDING_PAYMENT
                        && (occupancy == null || !"RESERVED".equals(occupancy.getStatus()))) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Pending booking attempt has no active schedule reservation");
                }
                if (payment.getPaymentStatus() == PaymentStatus.CREATED || payment.getPaymentStatus() == PaymentStatus.PENDING
                        || payment.getPaymentStatus() == PaymentStatus.OVERDUE) {
                    payment.markAsFailed();
                }
                payments.save(payment);
                if (attempt != null && attempt.getStatus() == BookingAttemptStatus.PENDING_PAYMENT) {
                    attempt.setStatus(BookingAttemptStatus.CANCELLED);
                    if (occupancy != null && "RESERVED".equals(occupancy.getStatus())) occupancy.setStatus("CANCELLED");
                }
                job.setStatus("FAILED");
                if (payment.getExternalCreationMayHaveStartedAt() != null) enqueueCompensation(payment.getId());
            }
        }
        job.setLeaseToken(null);
        job.setLockedUntil(null);
        job.setUpdatedAt(clock.instant());
        jobs.save(job);

        PaymentProcessingJobReviewEntity review = new PaymentProcessingJobReviewEntity();
        review.setId(UUID.randomUUID());
        review.setJobId(jobId);
        review.setPaymentId(payment.getId());
        review.setAdminUserId(admin.getUserId());
        review.setAction(request.action().name());
        review.setNote(request.note().trim());
        review.setCreatedAt(clock.instant());
        reviews.save(review);

        return new PaymentProcessingManualReviewResolutionResponse(jobId, job.getStatus(), request.action(),
                admin.getUserId(), review.getCreatedAt());
    }

    private User requireAdmin() {
        User user = securityUtils.getCurrentUser();
        if (user.getRole() != UserRole.ADMIN || user.getStatus() != UserStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access is required");
        }
        return user;
    }

    private PaymentProcessingManualReviewResponse response(PaymentProcessingJobEntity job, Payment payment) {
        return new PaymentProcessingManualReviewResponse(job.getId(), job.getPaymentId(),
                payment.getPaymentStatus().name(), payment.getExternalPaymentId(), job.getStatus(), job.getAttempts(),
                job.getLastError(), payment.getExternalCreationMayHaveStartedAt(), job.getUpdatedAt());
    }

    private void enqueueCompensation(UUID paymentId) {
        if (compensations.findByPaymentId(paymentId).isPresent()) return;
        var now = clock.instant();
        var job = new com.soupulsar.infrastructure.persistence.entity.payment.PaymentCompensationJobEntity();
        job.setId(UUID.randomUUID());
        job.setPaymentId(paymentId);
        job.setStatus("QUEUED");
        job.setAttempts(0);
        job.setAvailableAt(now.plusSeconds(300));
        job.setCreatedAt(now);
        job.setUpdatedAt(now);
        compensations.save(job);
    }
}
