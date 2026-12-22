package com.soupulsar.application.booking;

import java.time.*;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/** Resolves the financial confirmation time, preferring Asaas confirmedDate and using event dateCreated only as a same-day fallback. */
public final class AsaasPaymentConfirmationTime {
    private static final ZoneId ASAAS_BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");
    private AsaasPaymentConfirmationTime() { }

    public static Optional<Instant> resolve(String confirmedDate, String paymentConfirmedEventCreatedAt, Instant expiresAt) {
        String value = confirmedDate == null ? "" : confirmedDate.trim();
        if (value.isEmpty()) return parseInstant(paymentConfirmedEventCreatedAt);
        Optional<Instant> exact = parseInstant(value);
        if (exact.isPresent()) return exact;
        try {
            LocalDate date = LocalDate.parse(value);
            LocalDate expiryDate = expiresAt.atZone(ASAAS_BUSINESS_ZONE).toLocalDate();
            if (date.isBefore(expiryDate)) return Optional.of(date.atStartOfDay(ASAAS_BUSINESS_ZONE).toInstant());
            if (date.isAfter(expiryDate)) return Optional.of(date.atStartOfDay(ASAAS_BUSINESS_ZONE).toInstant());
            // confirmedDate/paymentDate are date-only in Asaas payloads. On the expiry date,
            // use the provider-created PAYMENT_CONFIRMED event time, and only if its Sao Paulo
            // date agrees with confirmedDate.
            Optional<Instant> eventInstant = parseInstant(paymentConfirmedEventCreatedAt);
            if (eventInstant.isPresent()
                    && eventInstant.get().atZone(ASAAS_BUSINESS_ZONE).toLocalDate().equals(date)) {
                return eventInstant;
            }
            return Optional.empty();
        } catch (DateTimeParseException ignored) {
            return Optional.empty();
        }
    }

    /** Backward-compatible helper used by narrow domain tests and old callers. */
    public static Optional<Instant> resolve(String confirmedDate, Instant expiresAt) {
        return resolve(confirmedDate, null, expiresAt);
    }

    private static Optional<Instant> parseInstant(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) return Optional.empty();
        String value = rawValue.trim();
        try { return Optional.of(Instant.parse(value)); } catch (DateTimeParseException ignored) { }
        try { return Optional.of(OffsetDateTime.parse(value).toInstant()); } catch (DateTimeParseException ignored) { }
        try { return Optional.of(LocalDateTime.parse(value).atZone(ASAAS_BUSINESS_ZONE).toInstant()); } catch (DateTimeParseException ignored) { }
        try { return Optional.of(LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss[.SSS]")).atZone(ASAAS_BUSINESS_ZONE).toInstant()); } catch (DateTimeParseException ignored) { }
        return Optional.empty();
    }
}
