package com.soupulsar.application.booking;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BookingExpirationWorker {
    private final BookingExpirationService expirationService;

    @Scheduled(fixedDelayString = "${app.scheduling.booking-expiration-delay-ms:5000}")
    public void expireNext() {
        while (expirationService.expireNext()) { /* drain the current expired batch */ }
    }
}
