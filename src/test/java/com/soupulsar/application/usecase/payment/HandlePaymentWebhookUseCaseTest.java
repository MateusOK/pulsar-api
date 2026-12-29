package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.booking.ConfirmBookingAttemptUseCase;
import com.soupulsar.application.session.ConfirmSessionUseCase;
import com.soupulsar.application.dto.request.AsaasWebhookRequest;
import com.soupulsar.domain.model.enums.GatewayPaymentEvent;
import com.soupulsar.domain.model.enums.PaymentMethod;
import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.vo.Money;
import com.soupulsar.domain.model.vo.PaymentAmounts;
import com.soupulsar.domain.model.vo.PaymentSplit;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.domain.repository.WebhookEventRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class HandlePaymentWebhookUseCaseTest {
    private final WebhookEventRepository webhookEvents = mock(WebhookEventRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final ConfirmSessionUseCase confirmSession = mock(ConfirmSessionUseCase.class);
    private final ConfirmBookingAttemptUseCase confirmBooking = mock(ConfirmBookingAttemptUseCase.class);
    private final HandlePaymentWebhookUseCase useCase = new HandlePaymentWebhookUseCase(
            webhookEvents, payments, confirmSession, confirmBooking);

    @Test
    void confirmsBookingAttemptByExternalPaymentIdWhenExternalReferenceIsMissing() {
        assertBookingFallback(null);
    }

    @Test
    void confirmsBookingAttemptByExternalPaymentIdWhenExternalReferenceIsMalformed() {
        assertBookingFallback("not-a-local-payment-uuid");
    }

    @Test
    void acceptsRepeatedCompletedRefundWhenPaymentIsAlreadyRefunded() {
        String externalPaymentId = "asaas-payment-456";
        Payment payment = Payment.restore(UUID.randomUUID(), null, UUID.randomUUID(), UUID.randomUUID(),
                externalPaymentId, "https://pay.test",
                new PaymentAmounts(new Money(new BigDecimal("20")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("2")), new Money(new BigDecimal("18"))),
                PaymentMethod.PIX, PaymentStatus.REFUNDED, null, null);
        when(webhookEvents.existsByExternalEventId("refund-event-2")).thenReturn(false);
        when(payments.findByExternalPaymentIdForUpdate(externalPaymentId)).thenReturn(Optional.of(payment));

        useCase.execute("refund-event-2", externalPaymentId, null, GatewayPaymentEvent.REFUNDED,
                List.of(new AsaasWebhookRequest.Refund("DONE")));

        verify(webhookEvents).save(any());
        verify(payments, never()).save(any());
    }

    @Test
    void acknowledgesPaidWebhookWhenBookingPaymentIsAlreadyRefunded() {
        String externalPaymentId = "asaas-payment-457";
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.restore(paymentId, null, UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), externalPaymentId, "https://pay.test",
                new PaymentAmounts(new Money(new BigDecimal("20")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("2")), new Money(new BigDecimal("18"))),
                PaymentMethod.PIX, PaymentStatus.REFUNDED, null, null);
        when(webhookEvents.existsByExternalEventId("late-paid-event")).thenReturn(false);
        when(payments.findById(paymentId)).thenReturn(Optional.of(payment));

        useCase.execute("late-paid-event", externalPaymentId, paymentId.toString(), "2026-12-28",
                "2026-12-28T19:57:12Z", GatewayPaymentEvent.PAID, List.of());

        verify(webhookEvents).save(any());
        verifyNoInteractions(confirmBooking, confirmSession);
        verify(payments, never()).save(any());
        assertEquals(PaymentStatus.REFUNDED, payment.getPaymentStatus());
    }

    @Test
    void acceptsOverdueEventWhenPaymentWasAlreadyCancelled() {
        String externalPaymentId = "asaas-payment-789";
        Payment payment = paymentWithStatus(externalPaymentId, PaymentStatus.CANCELLED);
        when(webhookEvents.existsByExternalEventId("overdue-event-1")).thenReturn(false);
        when(payments.findByExternalPaymentIdForUpdate(externalPaymentId)).thenReturn(Optional.of(payment));

        useCase.execute("overdue-event-1", externalPaymentId, null, GatewayPaymentEvent.OVERDUE, List.of());

        verify(webhookEvents).save(any());
        verify(payments, never()).save(any());
        assertEquals(PaymentStatus.CANCELLED, payment.getPaymentStatus());
    }

    @Test
    void marksPendingPaymentAsOverdue() {
        String externalPaymentId = "asaas-payment-790";
        Payment payment = paymentWithStatus(externalPaymentId, PaymentStatus.PENDING);
        when(webhookEvents.existsByExternalEventId("overdue-event-2")).thenReturn(false);
        when(payments.findByExternalPaymentIdForUpdate(externalPaymentId)).thenReturn(Optional.of(payment));

        useCase.execute("overdue-event-2", externalPaymentId, null, GatewayPaymentEvent.OVERDUE, List.of());

        verify(payments).save(payment);
        assertEquals(PaymentStatus.OVERDUE, payment.getPaymentStatus());
    }

    @Test
    void rejectsOverdueEventForPaymentThatHasNotReachedPending() {
        String externalPaymentId = "asaas-payment-791";
        Payment payment = paymentWithStatus(externalPaymentId, PaymentStatus.CREATED);
        when(webhookEvents.existsByExternalEventId("overdue-event-3")).thenReturn(false);
        when(payments.findByExternalPaymentIdForUpdate(externalPaymentId)).thenReturn(Optional.of(payment));

        assertThrows(IllegalStateException.class,
                () -> useCase.execute("overdue-event-3", externalPaymentId, null, GatewayPaymentEvent.OVERDUE, List.of()));

        verify(payments, never()).save(any());
    }

    private Payment paymentWithStatus(String externalPaymentId, PaymentStatus status) {
        return Payment.restore(UUID.randomUUID(), null, UUID.randomUUID(), UUID.randomUUID(), externalPaymentId,
                "https://pay.test", new PaymentAmounts(new Money(new BigDecimal("20")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("2")), new Money(new BigDecimal("18"))),
                PaymentMethod.PIX, status, null, null);
    }

    private void assertBookingFallback(String localReference) {
        UUID paymentId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        String externalId = "asaas-payment-123";
        Payment payment = Payment.restore(paymentId, null, attemptId, UUID.randomUUID(), UUID.randomUUID(),
                externalId, "https://pay.test", new PaymentAmounts(new Money(new BigDecimal("20")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("2")), new Money(new BigDecimal("18"))),
                PaymentMethod.PIX, PaymentStatus.PENDING, null, null);
        when(webhookEvents.existsByExternalEventId("event-1")).thenReturn(false);
        when(payments.findByExternalPaymentId(externalId)).thenReturn(Optional.of(payment));

        useCase.execute("event-1", externalId, localReference, "2026-12-22", "2026-12-22T17:00:00Z",
                GatewayPaymentEvent.PAID, List.of());

        verify(confirmBooking).execute(paymentId, externalId, "2026-12-22", "2026-12-22T17:00:00Z");
        verify(payments, never()).save(any());
        verifyNoInteractions(confirmSession);
    }
}
