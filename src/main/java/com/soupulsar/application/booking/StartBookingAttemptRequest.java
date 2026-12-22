package com.soupulsar.application.booking;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.UUID;
import com.soupulsar.domain.model.enums.PaymentMethod;

public record StartBookingAttemptRequest(@NotNull UUID specialistId,
                                         @NotNull LocalDateTime startAt,
                                         @NotNull LocalDateTime endAt,
                                         @NotNull PaymentMethod paymentMethod) { }
