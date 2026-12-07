package com.soupulsar.infrastructure.persistence.mapper.payment;

import com.soupulsar.domain.model.enums.PaymentMethod;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.vo.Money;
import com.soupulsar.domain.model.vo.PaymentAmounts;
import com.soupulsar.domain.model.vo.PaymentSplit;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PaymentMapperTest {

    @Test
    void preservesPaymentLinkWhenMappingToEntityAndBack() {
        Payment payment = Payment.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new PaymentAmounts(new Money(new BigDecimal("100.00")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("10.00")), new Money(new BigDecimal("90.00"))),
                PaymentMethod.CREDIT_CARD
        );
        String paymentUrl = "https://asaas.example/payment/123";
        payment.markAsPending("external-payment-123", paymentUrl);

        Payment restoredPayment = PaymentMapper.toModel(PaymentMapper.toEntity(payment));

        assertEquals(payment.getId(), restoredPayment.getId());
        assertEquals(paymentUrl, restoredPayment.getPaymentLink());
    }
}
