package com.soupulsar.application.booking;

import com.soupulsar.application.dto.response.ExternalPaymentResult;
import com.soupulsar.application.interfaces.PaymentGateway;
import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.model.enums.PaymentMethod;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.vo.*;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.infrastructure.persistence.entity.payment.PaymentCompensationJobEntity;
import com.soupulsar.infrastructure.persistence.repository.PaymentProcessingJobJpaRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.*;

class PaymentCompensationWorkerTest {
    private final PaymentCompensationJobService jobs = mock(PaymentCompensationJobService.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final PaymentProcessingJobJpaRepository processing = mock(PaymentProcessingJobJpaRepository.class);
    private final PaymentGateway gateway = mock(PaymentGateway.class);
    private final PaymentCompensationStateService states = mock(PaymentCompensationStateService.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void cancelsUnpaidProviderChargeAndCompletesCompensation() {
        var payment = payment(PaymentStatus.CANCELLED); var job = job(payment.getId());
        when(jobs.claim()).thenReturn(Optional.of(job));
        when(payments.findById(payment.getId())).thenReturn(Optional.of(payment));
        when(gateway.retrievePaymentStatus("asaas-1")).thenReturn("PENDING");
        when(gateway.isPaymentRefunded("asaas-1")).thenReturn(false);

        worker().processNext();

        verify(gateway).cancelPayment("asaas-1");
        verify(jobs).finish(job.getId(), job.getLeaseToken(), null);
    }

    @Test
    void doesNotIssueDuplicateRefundWhenAsaasReportsRefundOperation() {
        var payment = payment(PaymentStatus.PAID); var job = job(payment.getId());
        when(jobs.claim()).thenReturn(Optional.of(job));
        when(payments.findById(payment.getId())).thenReturn(Optional.of(payment));
        when(gateway.retrievePaymentStatus("asaas-1")).thenReturn("RECEIVED");
        when(gateway.isPaymentRefunded("asaas-1")).thenReturn(false);
        when(gateway.hasRefundOperation("asaas-1")).thenReturn(true);
        when(states.markRefundPending(payment.getId())).thenReturn(true);

        worker().processNext();

        verify(gateway, never()).refundPayment(any(), anyDouble());
        verify(jobs).finish(eq(job.getId()), eq(job.getLeaseToken()), anyString());
    }

    private PaymentCompensationWorker worker() {
        return new PaymentCompensationWorker(jobs, payments, processing, gateway, states, clock);
    }
    private PaymentCompensationJobEntity job(UUID paymentId) {
        var job = new PaymentCompensationJobEntity(); job.setId(UUID.randomUUID()); job.setPaymentId(paymentId); job.setLeaseToken(UUID.randomUUID());
        when(gateway.findPaymentByExternalReference(job.getPaymentId().toString())).thenReturn(Optional.of(new ExternalPaymentResult("asaas-1", "url")));
        return job;
    }
    private Payment payment(PaymentStatus status) {
        var payment = Payment.restore(UUID.randomUUID(), null, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "asaas-1", "url", new PaymentAmounts(new Money(new BigDecimal("20")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("2")), new Money(new BigDecimal("18"))), PaymentMethod.PIX,
                status, null, null);
        return payment;
    }
}
