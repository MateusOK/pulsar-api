package com.soupulsar.domain.booking;

import com.soupulsar.domain.model.booking.BookingAttempt;
import com.soupulsar.domain.model.enums.BookingAttemptStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class BookingAttemptTest {
    @Test
    void consumesOnlyOnceFromPendingState() {
        BookingAttempt attempt = BookingAttempt.create(UUID.randomUUID(), UUID.randomUUID(),
                LocalDateTime.now(), LocalDateTime.now().plusHours(1), Instant.now().plusSeconds(900), "key", "hash");

        attempt.consume();

        assertEquals(BookingAttemptStatus.CONSUMED, attempt.getStatus());
        assertThrows(IllegalStateException.class, attempt::expire);
    }

    @Test
    void rejectsInvalidInterval() {
        LocalDateTime start = LocalDateTime.now();
        assertThrows(IllegalArgumentException.class, () -> BookingAttempt.create(UUID.randomUUID(), UUID.randomUUID(),
                start, start, Instant.now().plusSeconds(900), "key", "hash"));
    }
}
