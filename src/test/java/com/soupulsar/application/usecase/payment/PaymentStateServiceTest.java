package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.dto.response.ExternalPaymentResult;
import com.soupulsar.domain.model.enums.*;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.vo.*;
import com.soupulsar.domain.repository.PaymentRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class PaymentStateServiceTest {
    private final PaymentRepository repository = mock(PaymentRepository.class);
    private final PaymentStateService service = new PaymentStateService(repository,
            Clock.fixed(Instant.parse("2026-12-22T17:00:00Z"), ZoneOffset.UTC));

    @Test
    void workerDoesNotRegressPaidPaymentToPending() {
        Payment paid = Payment.restore(UUID.randomUUID(), null, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                null, null, new PaymentAmounts(new Money(new BigDecimal("20")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("2")), new Money(new BigDecimal("18"))),
                PaymentMethod.PIX, PaymentStatus.PAID, Instant.now(), null);
        when(repository.findByIdForUpdate(paid.getId())).thenReturn(Optional.of(paid));

        service.recordExternalPending(paid.getId(), new ExternalPaymentResult("asaas-id", "https://pay"));

        assertEquals(PaymentStatus.PAID, paid.getPaymentStatus());
        verify(repository, never()).save(any());
    }

    @Test
    void externalCreationMarkerCanOnlyBeAcquiredOnce() {
        UUID paymentId = UUID.randomUUID();
        when(repository.markExternalCreationMayHaveStarted(paymentId, Instant.parse("2026-12-22T17:00:00Z")))
                .thenReturn(true, false);

        org.junit.jupiter.api.Assertions.assertTrue(service.markExternalCreationMayHaveStarted(paymentId));
        org.junit.jupiter.api.Assertions.assertFalse(service.markExternalCreationMayHaveStarted(paymentId));
    }
}
