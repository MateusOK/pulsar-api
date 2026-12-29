package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.dto.request.AsaasWebhookRequest;
import com.soupulsar.application.session.ConfirmSessionUseCase;
import com.soupulsar.application.booking.ConfirmBookingAttemptUseCase;
import com.soupulsar.application.booking.BookingAttemptNotConfirmableException;
import com.soupulsar.domain.model.enums.GatewayPaymentEvent;
import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.payment.WebhookEvent;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.domain.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Slf4j
public class HandlePaymentWebhookUseCase {

    private final WebhookEventRepository webhookEventRepository;
    private final PaymentRepository paymentRepository;
    private final ConfirmSessionUseCase confirmSessionUseCase;
    private final ConfirmBookingAttemptUseCase confirmBookingAttemptUseCase;

    @Transactional
    public void execute(String externalEventId, String externalPaymentId, GatewayPaymentEvent event, List<AsaasWebhookRequest.Refund> refunds) {
        execute(externalEventId, externalPaymentId, null, event, refunds);
    }

    @Transactional
    public void execute(String externalEventId, String externalPaymentId, String localPaymentReference,
                        GatewayPaymentEvent event, List<AsaasWebhookRequest.Refund> refunds) {
        execute(externalEventId, externalPaymentId, localPaymentReference, null, event, refunds);
    }

    @Transactional
    public void execute(String externalEventId, String externalPaymentId, String localPaymentReference,
                        String confirmedDate, GatewayPaymentEvent event, List<AsaasWebhookRequest.Refund> refunds) {
        execute(externalEventId, externalPaymentId, localPaymentReference, confirmedDate, null, event, refunds);
    }

    @Transactional
    public void execute(String externalEventId, String externalPaymentId, String localPaymentReference,
                        String confirmedDate, String paymentConfirmedEventCreatedAt,
                        GatewayPaymentEvent event, List<AsaasWebhookRequest.Refund> refunds) {

        if (externalEventId == null || externalEventId.isEmpty()){
            throw new IllegalArgumentException("External event ID cannot be null or empty");
        }
        if (webhookEventRepository.existsByExternalEventId(externalEventId)){
            return;
        }

        // Keep event insertion and financial/session updates in one transaction. If a concurrent
        // delivery wins the unique constraint, let this transaction fail so the provider retries;
        // swallowing a constraint error here can leave the transaction rollback-only while
        // falsely acknowledging an event that was never processed by this invocation.
        webhookEventRepository.save(WebhookEvent.create(externalEventId, externalPaymentId, event));

        if (event == GatewayPaymentEvent.PAID) {
            Payment payment = findBookingPayment(localPaymentReference, externalPaymentId);
            if (payment != null && payment.getBookingAttemptId() != null) {
                if (payment.getPaymentStatus() == PaymentStatus.REFUNDED) {
                    log.warn("Ignoring payment confirmation for already refunded booking payment: paymentId={}",
                            payment.getId());
                    return;
                }
                try {
                    confirmBookingAttemptUseCase.execute(payment.getId(), externalPaymentId, confirmedDate,
                            paymentConfirmedEventCreatedAt);
                } catch (BookingAttemptNotConfirmableException unbookable) {
                    // Expired/cancelled attempts already have a persisted compensation job.
                    // Acknowledge this event so Asaas does not retry forever; that job will
                    // cancel/refund the payment without creating a session.
                }
                return;
            }
        }

        Payment payment = findPaymentForUpdate(externalPaymentId, localPaymentReference);

        if (!handleGatewayEvent(payment, event, refunds)) {
            return;
        }

        paymentRepository.save(payment);

        if (payment.getPaymentStatus() == PaymentStatus.PAID) {
            if (payment.getSessionId() != null) confirmSessionUseCase.execute(payment.getSessionId());
        }

    }

    private Payment findPaymentForUpdate(String externalPaymentId, String localPaymentReference) {
        if (localPaymentReference != null && !localPaymentReference.isBlank()) {
            try {
                var local = paymentRepository.findByIdForUpdate(java.util.UUID.fromString(localPaymentReference));
                if (local.isPresent()) return local.get();
            } catch (IllegalArgumentException ignored) { }
        }
        return paymentRepository.findByExternalPaymentIdForUpdate(externalPaymentId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found for external payment ID: " + externalPaymentId));
    }

    /**
     * Resolve the payment by the local reference when possible, then fall back to the external ID.
     * Asaas normally echoes externalReference, but a missing/malformed value must not route a
     * booking-attempt payment through the legacy session-only state transition.
     */
    private Payment findBookingPayment(String localPaymentReference, String externalPaymentId) {
        if (localPaymentReference != null && !localPaymentReference.isBlank()) {
            try {
                Payment payment = paymentRepository.findById(UUID.fromString(localPaymentReference)).orElse(null);
                if (payment != null && payment.getBookingAttemptId() != null) return payment;
            } catch (IllegalArgumentException ignored) {
                // Fall through to the provider payment ID lookup.
            }
        }
        return paymentRepository.findByExternalPaymentId(externalPaymentId)
                .filter(payment -> payment.getBookingAttemptId() != null)
                .orElse(null);
    }

    private boolean handleGatewayEvent(Payment payment, GatewayPaymentEvent event, List<AsaasWebhookRequest.Refund> refunds) {

        switch (event) {
            case PAID -> {
                payment.markAsPaid();
                return true;
            }
            case OVERDUE -> {
                return switch (payment.getPaymentStatus()) {
                    case PENDING -> {
                        payment.markAsOverdue();
                        yield true;
                    }
                    case OVERDUE, PAID, FAILED, REFUNDED, REFUND_PENDING, CANCELLED -> {
                        log.warn("Ignoring out-of-order overdue webhook: paymentId={}, paymentStatus={}",
                                payment.getId(), payment.getPaymentStatus());
                        yield false;
                    }
                    case CREATED -> {
                        payment.markAsOverdue();
                        yield false;
                    }
                };
            }
            case FAILED -> {
                payment.markAsFailed();
                return true;
            }
            case REFUNDED -> {
                if (hasCompletedRefund(refunds)) {
                    if (payment.getPaymentStatus() == PaymentStatus.REFUNDED) {
                        return false;
                    }
                    payment.markAsRefunded();
                    return true;
                }
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    private boolean hasCompletedRefund(List<AsaasWebhookRequest.Refund> refunds) {
        return refunds != null &&
                refunds.stream()
                        .anyMatch(refund -> "DONE".equalsIgnoreCase(refund.status()));
    }
}
