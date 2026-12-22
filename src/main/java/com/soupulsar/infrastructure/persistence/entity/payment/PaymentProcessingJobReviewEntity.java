package com.soupulsar.infrastructure.persistence.entity.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_processing_job_reviews")
@Getter
@Setter
public class PaymentProcessingJobReviewEntity {
    @Id private UUID id;
    @Column(nullable = false) private UUID jobId;
    @Column(nullable = false) private UUID paymentId;
    @Column(nullable = false) private UUID adminUserId;
    @Column(nullable = false, length = 48) private String action;
    @Column(nullable = false, columnDefinition = "text") private String note;
    @Column(nullable = false) private Instant createdAt;
}
