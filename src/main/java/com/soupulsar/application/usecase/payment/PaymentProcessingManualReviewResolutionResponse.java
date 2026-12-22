package com.soupulsar.application.usecase.payment;

import java.time.Instant;
import java.util.UUID;

public record PaymentProcessingManualReviewResolutionResponse(UUID jobId, String status,
                                                              PaymentProcessingManualReviewRequest.Action action,
                                                              UUID reviewedBy, Instant reviewedAt) { }
