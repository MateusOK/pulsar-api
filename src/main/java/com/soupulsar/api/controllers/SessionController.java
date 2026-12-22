package com.soupulsar.api.controllers;

import com.soupulsar.application.dto.request.CompleteSessionRequest;
import com.soupulsar.application.dto.request.RescheduleSessionRequest;
import com.soupulsar.application.dto.request.ScheduleSessionRequest;
import com.soupulsar.application.dto.response.ScheduleSessionResponse;
import com.soupulsar.application.dto.response.SessionResponse;
import com.soupulsar.application.booking.BookingAttemptResponse;
import com.soupulsar.application.booking.BookingAttemptService;
import com.soupulsar.application.session.CancelSessionUseCase;
import com.soupulsar.application.session.CompleteSessionUseCase;
import com.soupulsar.application.session.RescheduleSessionUseCase;
import com.soupulsar.application.session.ScheduleSessionUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/sessions")
@Tag(name = "Sessions", description = "Endpoints for managing sessions")
@RequiredArgsConstructor
public class SessionController {

    private final BookingAttemptService bookingAttemptService;
    private final CancelSessionUseCase cancelSessionUseCase;
    private final RescheduleSessionUseCase rescheduleSessionUseCase;
    private final CompleteSessionUseCase completeSessionUseCase;

    @Operation(summary = "Schedule a Session", description = "Schedule a new session with a specialist")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "201", description = "Session scheduled successfully", content = @Content(schema = @Schema(implementation = ScheduleSessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request data")
    })
    @PostMapping
    public ResponseEntity<BookingAttemptResponse> scheduleSession(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody @Valid ScheduleSessionRequest request) {
        BookingAttemptResponse response = bookingAttemptService.startLegacyScheduleRequest(
                request.clientId(), request.specialistId(), request.startTime(), request.endTime(), idempotencyKey);
        return ResponseEntity.created(URI.create("/api/booking-attempts/" + response.bookingAttemptId())).body(response);
    }

    @Operation(summary = "Cancel a Session", description = "Cancel an existing session by its ID")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Session canceled successfully", content = @Content(schema = @Schema(implementation = SessionResponse.class))),
            @ApiResponse(responseCode = "404", description = "Session not found")
    })
    @PatchMapping("/{sessionId}/cancel")
    public ResponseEntity<SessionResponse> cancelSession(@PathVariable UUID sessionId) {
        return ResponseEntity.ok(cancelSessionUseCase.execute(sessionId));
    }

    @Operation(summary = "Complete a Session", description = "Report the final outcome (COMPLETED, CANCELLED, NO_SHOW) for a session pending completion")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Session outcome recorded successfully", content = @Content(schema = @Schema(implementation = SessionResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid request data or unauthorized specialist"),
            @ApiResponse(responseCode = "404", description = "Session not found"),
            @ApiResponse(responseCode = "409", description = "Session is not pending completion")
    })
    @PatchMapping("/{sessionId}/complete")
    public ResponseEntity<SessionResponse> completeSession(
            @PathVariable UUID sessionId,
            @RequestBody @Valid CompleteSessionRequest request
    ) {
        return ResponseEntity.ok(completeSessionUseCase.execute(sessionId, request));
    }

    @PutMapping("/reschedule")
    public ResponseEntity<ScheduleSessionResponse> updateSession(@RequestBody RescheduleSessionRequest request) {
        return ResponseEntity.ok(rescheduleSessionUseCase.execute(request));
    }
}
