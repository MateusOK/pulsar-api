package com.soupulsar.domain.model.booking;

import com.soupulsar.domain.model.enums.BookingAttemptStatus;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
public class BookingAttempt {
    private final UUID id;
    private final UUID clientId;
    private final UUID specialistId;
    private final LocalDateTime startAt;
    private final LocalDateTime endAt;
    private final Instant expiresAt;
    private final String idempotencyKey;
    private final String requestHash;
    private BookingAttemptStatus status;

    private BookingAttempt(UUID id, UUID clientId, UUID specialistId, LocalDateTime startAt,
                           LocalDateTime endAt, Instant expiresAt, String idempotencyKey,
                           String requestHash, BookingAttemptStatus status) {
        if (id == null || clientId == null || specialistId == null || startAt == null || endAt == null
                || !endAt.isAfter(startAt) || expiresAt == null || idempotencyKey == null
                || idempotencyKey.isBlank() || requestHash == null || requestHash.isBlank() || status == null) {
            throw new IllegalArgumentException("Invalid booking attempt data");
        }
        this.id = id;
        this.clientId = clientId;
        this.specialistId = specialistId;
        this.startAt = startAt;
        this.endAt = endAt;
        this.expiresAt = expiresAt;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.status = status;
    }

    public static BookingAttempt create(UUID clientId, UUID specialistId, LocalDateTime startAt,
                                        LocalDateTime endAt, Instant expiresAt, String idempotencyKey,
                                        String requestHash) {
        return new BookingAttempt(UUID.randomUUID(), clientId, specialistId, startAt, endAt, expiresAt,
                idempotencyKey, requestHash, BookingAttemptStatus.PENDING_PAYMENT);
    }

    public static BookingAttempt restore(UUID id, UUID clientId, UUID specialistId, LocalDateTime startAt,
                                         LocalDateTime endAt, Instant expiresAt, String idempotencyKey,
                                         String requestHash, BookingAttemptStatus status) {
        return new BookingAttempt(id, clientId, specialistId, startAt, endAt, expiresAt,
                idempotencyKey, requestHash, status);
    }

    public void consume() { transition(BookingAttemptStatus.CONSUMED); }
    public void expire() { transition(BookingAttemptStatus.EXPIRED); }
    public void cancel() { transition(BookingAttemptStatus.CANCELLED); }

    private void transition(BookingAttemptStatus target) {
        if (status != BookingAttemptStatus.PENDING_PAYMENT) {
            throw new IllegalStateException("Only pending booking attempts can transition");
        }
        status = target;
    }
}
