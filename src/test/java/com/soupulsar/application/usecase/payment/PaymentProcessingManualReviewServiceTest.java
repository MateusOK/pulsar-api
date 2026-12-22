package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.model.enums.*;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.domain.model.vo.*;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.infrastructure.persistence.entity.booking.BookingAttemptEntity;
import com.soupulsar.infrastructure.persistence.entity.booking.ScheduleOccupancyEntity;
import com.soupulsar.infrastructure.persistence.entity.payment.PaymentProcessingJobEntity;
import com.soupulsar.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PaymentProcessingManualReviewServiceTest {
    private final PaymentProcessingJobJpaRepository jobs = mock(PaymentProcessingJobJpaRepository.class);
    private final PaymentProcessingJobReviewJpaRepository reviews = mock(PaymentProcessingJobReviewJpaRepository.class);
    private final PaymentCompensationJobJpaRepository compensations = mock(PaymentCompensationJobJpaRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final BookingAttemptJpaRepository attempts = mock(BookingAttemptJpaRepository.class);
    private final ScheduleOccupancyJpaRepository occupancies = mock(ScheduleOccupancyJpaRepository.class);
    private final SecurityUtils securityUtils = mock(SecurityUtils.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-22T17:00:00Z"), ZoneOffset.UTC);
    private final PaymentProcessingManualReviewService service = new PaymentProcessingManualReviewService(
            jobs, reviews, compensations, payments, attempts, occupancies, securityUtils, clock);

    @Test
    void rejectsNonAdminBeforeReadingManualReviewQueue() {
        User specialist = mock(User.class);
        when(specialist.getRole()).thenReturn(UserRole.SPECIALIST);
        when(specialist.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(securityUtils.getCurrentUser()).thenReturn(specialist);

        ResponseStatusException error = assertThrows(ResponseStatusException.class, service::list);

        assertEquals(403, error.getStatusCode().value());
        verifyNoInteractions(jobs);
    }

    @Test
    void confirmsNoChargeClosesJobAndReleasesPendingReservationWithAudit() {
        User admin = mock(User.class);
        UUID adminId = UUID.randomUUID(), jobId = UUID.randomUUID(), paymentId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID(), clientId = UUID.randomUUID(), specialistId = UUID.randomUUID();
        when(admin.getRole()).thenReturn(UserRole.ADMIN);
        when(admin.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(admin.getUserId()).thenReturn(adminId);
        when(securityUtils.getCurrentUser()).thenReturn(admin);

        PaymentProcessingJobEntity job = new PaymentProcessingJobEntity();
        job.setId(jobId); job.setPaymentId(paymentId); job.setStatus("MANUAL_REVIEW");
        when(jobs.findById(jobId)).thenReturn(Optional.of(job));
        when(jobs.findByIdForUpdate(jobId)).thenReturn(Optional.of(job));

        BookingAttemptEntity attempt = new BookingAttemptEntity();
        attempt.setId(attemptId); attempt.setStatus(BookingAttemptStatus.PENDING_PAYMENT);
        when(attempts.findByIdForUpdate(attemptId)).thenReturn(Optional.of(attempt));
        ScheduleOccupancyEntity occupancy = new ScheduleOccupancyEntity();
        occupancy.setStatus("RESERVED");
        when(occupancies.findByBookingAttemptIdForUpdate(attemptId)).thenReturn(Optional.of(occupancy));

        Payment payment = Payment.restore(paymentId, null, attemptId, specialistId, clientId, null, null,
                new PaymentAmounts(new Money(new BigDecimal("20")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("2")), new Money(new BigDecimal("18"))),
                PaymentMethod.PIX, PaymentStatus.CREATED, null, null, Instant.now());
        when(payments.findById(paymentId)).thenReturn(Optional.of(payment));
        when(payments.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));
        when(compensations.findByPaymentId(paymentId)).thenReturn(Optional.empty());

        var result = service.resolve(jobId, new PaymentProcessingManualReviewRequest(
                PaymentProcessingManualReviewRequest.Action.CONFIRM_NO_CHARGE_AND_CLOSE,
                "Verified no matching charge in Asaas"));

        assertEquals("FAILED", result.status());
        assertEquals(PaymentStatus.FAILED, payment.getPaymentStatus());
        assertEquals(BookingAttemptStatus.CANCELLED, attempt.getStatus());
        assertEquals("CANCELLED", occupancy.getStatus());
        verify(payments).save(payment);
        verify(jobs).save(job);
        verify(compensations).save(any());
        verify(reviews).save(argThat(review -> review.getAdminUserId().equals(adminId)
                && review.getAction().equals("CONFIRM_NO_CHARGE_AND_CLOSE")
                && review.getNote().equals("Verified no matching charge in Asaas")));
    }

    @Test
    void retryReconciliationRequeuesJobAndPersistsAdminDecision() {
        User admin = mock(User.class);
        UUID adminId = UUID.randomUUID(), jobId = UUID.randomUUID(), paymentId = UUID.randomUUID();
        when(admin.getRole()).thenReturn(UserRole.ADMIN);
        when(admin.getStatus()).thenReturn(UserStatus.ACTIVE);
        when(admin.getUserId()).thenReturn(adminId);
        when(securityUtils.getCurrentUser()).thenReturn(admin);

        PaymentProcessingJobEntity job = new PaymentProcessingJobEntity();
        job.setId(jobId);
        job.setPaymentId(paymentId);
        job.setStatus("MANUAL_REVIEW");
        job.setAttempts(10);
        when(jobs.findById(jobId)).thenReturn(Optional.of(job));
        when(jobs.findByIdForUpdate(jobId)).thenReturn(Optional.of(job));
        Payment payment = Payment.restore(paymentId, null, null, UUID.randomUUID(), UUID.randomUUID(), null, null,
                new PaymentAmounts(new Money(new BigDecimal("20")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("2")), new Money(new BigDecimal("18"))),
                PaymentMethod.PIX, PaymentStatus.CREATED, null, null, Instant.now());
        when(payments.findById(paymentId)).thenReturn(Optional.of(payment));
        when(payments.findByIdForUpdate(paymentId)).thenReturn(Optional.of(payment));

        var result = service.resolve(jobId, new PaymentProcessingManualReviewRequest(
                PaymentProcessingManualReviewRequest.Action.RETRY_RECONCILIATION,
                "Check Asaas again after confirming gateway availability"));

        assertEquals("PROCESSING_UNKNOWN", result.status());
        assertEquals(0, job.getAttempts());
        assertEquals(clock.instant(), job.getAvailableAt());
        assertNull(job.getLeaseToken());
        verify(jobs).save(job);
        verify(reviews).save(argThat(review -> review.getAdminUserId().equals(adminId)
                && review.getAction().equals("RETRY_RECONCILIATION")));
        verifyNoInteractions(compensations);
    }
}
