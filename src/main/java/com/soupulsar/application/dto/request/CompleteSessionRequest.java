package com.soupulsar.application.dto.request;

import com.soupulsar.domain.model.enums.SessionStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Request DTO for specialist to report session completion outcome")
public record CompleteSessionRequest(
        @Schema(description = "Final status of the session (COMPLETED, CANCELLED, NO_SHOW)", example = "COMPLETED", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "Status cannot be null")
        SessionStatus status
) {
}
