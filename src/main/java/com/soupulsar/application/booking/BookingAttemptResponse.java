package com.soupulsar.application.booking;

import com.soupulsar.domain.model.enums.BookingAttemptStatus;

import java.time.Instant;
import java.util.UUID;

public record BookingAttemptResponse(UUID bookingAttemptId, UUID paymentId, UUID sessionId, BookingAttemptStatus status,
                                     com.soupulsar.domain.model.enums.PaymentStatus paymentStatus,
                                     String paymentUrl, Instant expiresAt) { }
