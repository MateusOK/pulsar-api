package com.soupulsar.application.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.UUID;

@Schema(description = "Request DTO for scheduling a session")
public record ScheduleSessionRequest(

        @Schema(description = "Optional legacy client ID; when provided it must match the authenticated user", example = "550e8400-e29b-41d4-a716-446655440000")
        UUID clientId,

        @Schema(description = "ID of the specialist for the session", example = "660e8400-e29b-41d4-a716-446655440000", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID specialistId,

        @Schema(description = "Start time of the session", example = "2024-07-01T10:00:00", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        LocalDateTime startTime,

        @Schema(description = "End time of the session", example = "2024-07-01T11:00:00", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        LocalDateTime endTime

) {
}