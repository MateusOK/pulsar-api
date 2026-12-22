package com.soupulsar.infrastructure.persistence.repository.impl;

import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.infrastructure.persistence.entity.payment.PaymentEntity;
import com.soupulsar.infrastructure.persistence.mapper.payment.PaymentMapper;
import com.soupulsar.infrastructure.persistence.repository.PaymentJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;
import java.time.Instant;

@RequiredArgsConstructor
@Repository
public class PaymentRepositoryImpl implements PaymentRepository {

    private final PaymentJpaRepository paymentJpaRepository;

    @Override
    public Optional<Payment> findById(UUID id) {
        return paymentJpaRepository.findById(id).map(PaymentMapper::toModel);
    }

    @Override
    public Payment save(Payment payment) {
        PaymentEntity entity = PaymentMapper.toEntity(payment);
        PaymentEntity saved = paymentJpaRepository.save(entity);
        return PaymentMapper.toModel(saved);
    }

    @Override
    public Payment saveAndFlush(Payment payment) {
        PaymentEntity entity = PaymentMapper.toEntity(payment);
        PaymentEntity saved = paymentJpaRepository.saveAndFlush(entity);
        return PaymentMapper.toModel(saved);
    }

    @Override
    public Optional<Payment> findByExternalPaymentId(String externalPaymentId) {
        return paymentJpaRepository.findByExternalPaymentId(externalPaymentId).map(PaymentMapper::toModel);
    }

    @Override
    public Optional<Payment> findBySessionId(UUID sessionId) {
        return paymentJpaRepository.findBySessionId(sessionId).map(PaymentMapper::toModel);
    }

    @Override
    public Optional<Payment> findByBookingAttemptId(UUID bookingAttemptId) {
        return paymentJpaRepository.findByBookingAttemptId(bookingAttemptId).map(PaymentMapper::toModel);
    }

    @Override
    public Optional<Payment> findByIdForUpdate(UUID id) {
        return paymentJpaRepository.findByIdForUpdate(id).map(PaymentMapper::toModel);
    }

    @Override
    public Optional<Payment> findByExternalPaymentIdForUpdate(String externalPaymentId) {
        return paymentJpaRepository.findByExternalPaymentIdForUpdate(externalPaymentId).map(PaymentMapper::toModel);
    }

    @Override
    public boolean markExternalCreationMayHaveStarted(UUID paymentId, Instant startedAt) {
        return paymentJpaRepository.markExternalCreationMayHaveStarted(paymentId, startedAt) == 1;
    }
}
