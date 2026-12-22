package com.soupulsar.application.usecase.payment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PaymentProcessingManualReviewRequest(@NotNull Action action,
                                                   @NotBlank @Size(max = 2000) String note) {
    public enum Action {
        RETRY_RECONCILIATION,
        CONFIRM_NO_CHARGE_AND_CLOSE
    }
}
