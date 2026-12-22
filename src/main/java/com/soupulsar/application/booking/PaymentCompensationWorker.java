package com.soupulsar.application.booking;

import com.soupulsar.application.interfaces.PaymentGateway;
import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentCompensationWorker {
    private final PaymentCompensationJobService jobs;
    private final PaymentRepository payments;
    private final com.soupulsar.infrastructure.persistence.repository.PaymentProcessingJobJpaRepository processingJobs;
    private final PaymentGateway gateway;
    private final PaymentCompensationStateService paymentStates;
    private final java.time.Clock clock;

    @Scheduled(fixedDelayString = "${app.scheduling.payment-compensation-delay-ms:5000}")
    public void processNext() {
        jobs.claim().ifPresent(job -> {
            String error = null;
            try { compensate(job.getPaymentId()); }
            catch (RuntimeException failure) {
                error = failure.getMessage();
                log.warn("Compensation for payment {} will be retried", job.getPaymentId(), failure);
            }
            jobs.finish(job.getId(), job.getLeaseToken(), error);
        });
    }

    private void compensate(java.util.UUID paymentId) {
        var payment = payments.findById(paymentId).orElseThrow();
        if (payment.getSessionId() != null) return;
        var processing = processingJobs.findByPaymentId(paymentId);
        if (processing.isPresent() && "PROCESSING".equals(processing.get().getStatus())
                && processing.get().getLockedUntil() != null && processing.get().getLockedUntil().isAfter(clock.instant())) {
            throw new IllegalStateException("Payment creation is still running; wait before compensation");
        }
        String externalId = payment.getExternalPaymentId();
        if (externalId == null) {
            var found = gateway.findPaymentByExternalReference(paymentId.toString());
            if (found.isEmpty()) {
                if (payment.getExternalCreationMayHaveStartedAt() != null
                        || (processing.isPresent() && !"FAILED".equals(processing.get().getStatus()))) {
                    throw new IllegalStateException("Payment creation has not been conclusively reconciled yet");
                }
                return;
            }
            externalId = found.get().externalReference();
        }
        String status = gateway.retrievePaymentStatus(externalId);
        if (gateway.isPaymentRefunded(externalId)) {
            paymentStates.markRefunded(paymentId);
            return;
        }
        if ("RECEIVED".equals(status) || "CONFIRMED".equals(status) || "RECEIVED_IN_CASH".equals(status)) {
            if (!paymentStates.markRefundPending(paymentId)) return;
            if (gateway.hasRefundOperation(externalId)) {
                throw new IllegalStateException("Refund is pending at Asaas");
            }
            var refreshed = payments.findById(paymentId).orElseThrow();
            if (refreshed.getPaymentStatus() == PaymentStatus.REFUND_PENDING) {
                gateway.refundPayment(externalId, refreshed.getAmounts().getFinalAmount().toDouble());
            }
            throw new IllegalStateException("Refund submitted; awaiting Asaas confirmation");
        }
        if ("PENDING".equals(status) || "OVERDUE".equals(status) || "AWAITING_RISK_ANALYSIS".equals(status)) {
            gateway.cancelPayment(externalId);
            return;
        }
        if ("DELETED".equals(status) || "CANCELLED".equals(status)) return;
        throw new IllegalStateException("Unknown Asaas payment status during compensation: " + status);
    }

}
