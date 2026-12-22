package com.soupulsar.infrastructure.persistence.entity.payment;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_compensation_jobs")
@Getter @Setter
public class PaymentCompensationJobEntity {
    @Id private UUID id;
    @Column(nullable = false, unique = true) private UUID paymentId;
    @Column(nullable = false, length = 24) private String status;
    @Column(nullable = false) private int attempts;
    @Column(nullable = false) private Instant availableAt;
    private Instant lockedUntil;
    private UUID leaseToken;
    @Column(columnDefinition = "text") private String lastError;
    @Column(nullable = false) private Instant createdAt;
    @Column(nullable = false) private Instant updatedAt;
}
