package com.soupulsar.infrastructure.persistence.entity.booking;

import com.soupulsar.domain.model.enums.BookingAttemptStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "booking_attempts", uniqueConstraints =
        @UniqueConstraint(name = "booking_attempts_idempotency_key", columnNames = {"client_id", "idempotency_key"}))
@Getter @Setter
public class BookingAttemptEntity {
    @Id private UUID id;
    @Column(nullable = false) private UUID clientId;
    @Column(nullable = false) private UUID specialistId;
    @Column(nullable = false) private LocalDateTime startAt;
    @Column(nullable = false) private LocalDateTime endAt;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private BookingAttemptStatus status;
    @Column(nullable = false) private Instant expiresAt;
    @Column(nullable = false) private String idempotencyKey;
    @Column(nullable = false, length = 64) private String requestHash;
    private UUID sessionId;
}
