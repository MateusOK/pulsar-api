package com.soupulsar.api.controllers;

import com.soupulsar.application.booking.BookingAttemptResponse;
import com.soupulsar.application.booking.BookingAttemptService;
import com.soupulsar.application.booking.StartBookingAttemptRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/booking-attempts")
@RequiredArgsConstructor
public class BookingAttemptController {
    private final BookingAttemptService bookingAttemptService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingAttemptResponse start(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                        @RequestBody @Valid StartBookingAttemptRequest request) {
        return bookingAttemptService.start(request, idempotencyKey);
    }

    @GetMapping("/{bookingAttemptId}")
    public BookingAttemptResponse get(@PathVariable UUID bookingAttemptId) {
        return bookingAttemptService.get(bookingAttemptId);
    }
}
