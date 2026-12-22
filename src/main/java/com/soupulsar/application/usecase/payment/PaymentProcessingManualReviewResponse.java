package com.soupulsar.application.usecase.payment;

import java.time.Instant;
import java.util.UUID;

public record PaymentProcessingManualReviewResponse(
        UUID jobId,
        UUID paymentId,
        String paymentStatus,
        String externalPaymentId,
        String status,
        int attempts,
        String lastError,
        Instant externalCreationMayHaveStartedAt,
        Instant updatedAt
) { }
