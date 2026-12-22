package com.soupulsar.application.usecase.payment;

import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.application.booking.BookingExpirationService;
import com.soupulsar.infrastructure.persistence.entity.payment.PaymentProcessingJobEntity;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.*;

class PaymentProcessingWorkerTest {
    @Test
    void processesClaimedJobAndCompletesOnlyItsLease() {
        PaymentProcessingJobService jobs = mock(PaymentProcessingJobService.class);
        ProcessPaymentUseCase processor = mock(ProcessPaymentUseCase.class);
        PaymentRepository payments = mock(PaymentRepository.class);
        BookingExpirationService bookings = mock(BookingExpirationService.class);
        PaymentProcessingJobEntity job = new PaymentProcessingJobEntity();
        UUID id = UUID.randomUUID();
        UUID token = UUID.randomUUID();
        UUID paymentId = UUID.randomUUID();
        job.setId(id); job.setLeaseToken(token); job.setPaymentId(paymentId);
        when(jobs.claim()).thenReturn(Optional.of(job));

        new PaymentProcessingWorker(jobs, processor, payments, bookings).processNext();

        verify(processor).execute(paymentId);
        verify(jobs).complete(id, token);
        verifyNoInteractions(payments);
    }

    @Test
    void confirmedDefinitiveRejectionFailsJobInsteadOfRetryingForever() {
        PaymentProcessingJobService jobs = mock(PaymentProcessingJobService.class);
        ProcessPaymentUseCase processor = mock(ProcessPaymentUseCase.class);
        PaymentRepository payments = mock(PaymentRepository.class);
        BookingExpirationService bookings = mock(BookingExpirationService.class);
        PaymentProcessingJobEntity job = new PaymentProcessingJobEntity();
        UUID id = UUID.randomUUID(); UUID token = UUID.randomUUID(); UUID paymentId = UUID.randomUUID();
        job.setId(id); job.setLeaseToken(token); job.setPaymentId(paymentId);
        when(jobs.claim()).thenReturn(Optional.of(job));
        doThrow(new RuntimeException("rejected")).when(processor).execute(paymentId);
        Payment payment = mock(Payment.class);
        when(payments.findById(paymentId)).thenReturn(Optional.of(payment));
        when(payment.getPaymentStatus()).thenReturn(PaymentStatus.FAILED);

        new PaymentProcessingWorker(jobs, processor, payments, bookings).processNext();

        verify(bookings).cancelAfterDefinitivePaymentFailure(paymentId);
        verify(jobs).fail(id, token, "rejected");
        verify(jobs, never()).retry(any(), any(), any());
    }

    @Test
    void doesNotLeaveExpiredCancelledPaymentJobInUnknownRetryLoop() {
        PaymentProcessingJobService jobs = mock(PaymentProcessingJobService.class);
        ProcessPaymentUseCase processor = mock(ProcessPaymentUseCase.class);
        PaymentRepository payments = mock(PaymentRepository.class);
        BookingExpirationService bookings = mock(BookingExpirationService.class);
        PaymentProcessingJobEntity job = new PaymentProcessingJobEntity();
        UUID id = UUID.randomUUID(), token = UUID.randomUUID(), paymentId = UUID.randomUUID();
        job.setId(id); job.setLeaseToken(token); job.setPaymentId(paymentId);
        when(jobs.claim()).thenReturn(Optional.of(job));
        doThrow(new IllegalStateException("reservation expired")).when(processor).execute(paymentId);
        Payment payment = mock(Payment.class);
        when(payments.findById(paymentId)).thenReturn(Optional.of(payment));
        when(payment.getPaymentStatus()).thenReturn(PaymentStatus.CANCELLED);

        new PaymentProcessingWorker(jobs, processor, payments, bookings).processNext();

        verify(jobs).fail(id, token, "reservation expired");
        verify(jobs, never()).retry(any(), any(), any());
        verifyNoInteractions(bookings);
    }
}
