package com.soupulsar.application.booking;

import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentCompensationStateService {
    private final PaymentRepository payments;
    private final java.time.Clock clock;

    @Transactional
    public boolean markRefundPending(UUID paymentId) {
        var payment = payments.findByIdForUpdate(paymentId).orElseThrow();
        if (payment.getSessionId() != null) return false;
        payment.markRefundPendingForLatePayment(clock.instant());
        payments.save(payment);
        return true;
    }

    @Transactional
    public void markRefunded(UUID paymentId) {
        var payment = payments.findByIdForUpdate(paymentId).orElseThrow();
        if (payment.getPaymentStatus() == PaymentStatus.CANCELLED) payment.markRefundPendingForLatePayment(clock.instant());
        if (payment.getPaymentStatus() == PaymentStatus.PAID) payment.requestRefund();
        if (payment.getPaymentStatus() == PaymentStatus.REFUND_PENDING) payment.markAsRefunded();
        payments.save(payment);
    }
}
