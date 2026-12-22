package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.dto.response.ExternalPaymentResult;
import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentStateService {
    private final PaymentRepository paymentRepository;
    private final java.time.Clock clock;

    @Transactional
    public void recordExternalPending(UUID paymentId, ExternalPaymentResult result) {
        var payment = paymentRepository.findByIdForUpdate(paymentId).orElseThrow();
        if (payment.getPaymentStatus() == PaymentStatus.CREATED) {
            payment.markAsPending(result.externalReference(), result.paymentUrl());
            paymentRepository.save(payment);
        } else if (payment.getPaymentStatus() == PaymentStatus.PENDING
                && !result.externalReference().equals(payment.getExternalPaymentId())) {
            throw new IllegalStateException("Asaas returned a different payment for an already pending payment");
        } else if (payment.getPaymentStatus() == PaymentStatus.CANCELLED) {
            payment.attachExternalReference(result.externalReference(), result.paymentUrl());
            paymentRepository.save(payment);
        }
        // PAID, REFUND_PENDING, REFUNDED, FAILED and CANCELLED are never regressed by a worker response.
    }

    @Transactional
    public void recordDefinitiveCreationFailure(UUID paymentId) {
        var payment = paymentRepository.findByIdForUpdate(paymentId).orElseThrow();
        if (payment.getPaymentStatus() == PaymentStatus.CREATED
                || payment.getPaymentStatus() == PaymentStatus.PENDING
                || payment.getPaymentStatus() == PaymentStatus.OVERDUE) {
            payment.markAsFailed();
            paymentRepository.save(payment);
        }
    }

    @Transactional
    public boolean markExternalCreationMayHaveStarted(UUID paymentId) {
        return paymentRepository.markExternalCreationMayHaveStarted(paymentId, clock.instant());
    }
}
