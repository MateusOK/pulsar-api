package com.soupulsar.infrastructure.persistence.mapper.payment;

import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.infrastructure.persistence.entity.payment.PaymentEntity;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class PaymentMapper {

    public static PaymentEntity toEntity(Payment payment) {
        if (payment == null) return null;
        return PaymentEntity.builder()
                .id(payment.getId())
                .sessionId(payment.getSessionId())
                .bookingAttemptId(payment.getBookingAttemptId())
                .specialistId(payment.getSpecialistId())
                .clientId(payment.getClientId())
                .externalPaymentId(payment.getExternalPaymentId())
                .paymentLink(payment.getPaymentLink())
                .paymentAmounts(PaymentAmountsMapper.toEmbeddable(payment.getAmounts()))
                .paymentSplit(PaymentSplitMapper.toEmbeddable(payment.getSplit()))
                .paymentMethod(payment.getPaymentMethod())
                .paymentStatus(payment.getPaymentStatus())
                .paidAt(payment.getPaidAt())
                .refundedAt(payment.getRefundedAt())
                .externalCreationMayHaveStartedAt(payment.getExternalCreationMayHaveStartedAt())
                .build();
    }

    public static Payment toModel(PaymentEntity entity) {
        if (entity == null) return null;

        return Payment.restore(
                entity.getId(),
                entity.getSessionId(),
                entity.getBookingAttemptId(),
                entity.getSpecialistId(),
                entity.getClientId(),
                entity.getExternalPaymentId(),
                entity.getPaymentLink(),
                PaymentAmountsMapper.toValueObject(entity.getPaymentAmounts()),
                PaymentSplitMapper.toValueObject(entity.getPaymentSplit()),
                entity.getPaymentMethod(),
                entity.getPaymentStatus(),
                entity.getPaidAt(),
                entity.getRefundedAt(),
                entity.getExternalCreationMayHaveStartedAt()
        );
    }
}
