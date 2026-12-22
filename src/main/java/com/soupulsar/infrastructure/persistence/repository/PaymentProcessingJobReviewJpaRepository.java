package com.soupulsar.infrastructure.persistence.repository;

import com.soupulsar.infrastructure.persistence.entity.payment.PaymentProcessingJobReviewEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PaymentProcessingJobReviewJpaRepository extends JpaRepository<PaymentProcessingJobReviewEntity, UUID> { }
