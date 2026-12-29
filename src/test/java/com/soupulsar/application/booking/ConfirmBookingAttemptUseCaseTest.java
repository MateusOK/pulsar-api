package com.soupulsar.application.booking;

import com.soupulsar.domain.model.enums.*;
import com.soupulsar.domain.event.SessionConfirmedEvent;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.vo.*;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.infrastructure.persistence.entity.booking.BookingAttemptEntity;
import com.soupulsar.infrastructure.persistence.entity.booking.ScheduleOccupancyEntity;
import com.soupulsar.infrastructure.persistence.repository.BookingAttemptJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.*;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ConfirmBookingAttemptUseCaseTest {
    private final BookingAttemptJpaRepository attempts = mock(BookingAttemptJpaRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final ScheduleOccupancyJpaRepository occupancies = mock(ScheduleOccupancyJpaRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

    @Test
    void delayedWebhookConfirmsWhenAsaasTimestampIsBeforeExpiry() {
        Fixture f = fixture(BookingAttemptStatus.EXPIRED, "EXPIRED", PaymentStatus.CANCELLED,
                Instant.parse("2026-12-22T17:15:00Z"));
        when(attempts.findByIdForUpdate(f.attemptId)).thenReturn(Optional.of(f.attempt));
        when(payments.findById(f.paymentId)).thenReturn(Optional.of(f.payment));
        when(payments.findByIdForUpdate(f.paymentId)).thenReturn(Optional.of(f.payment));
        when(occupancies.findByBookingAttemptIdForUpdate(f.attemptId)).thenReturn(Optional.of(f.occupancy));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var useCase = new ConfirmBookingAttemptUseCase(attempts, payments, occupancies, sessions, eventPublisher,
                Clock.fixed(Instant.parse("2026-12-22T17:17:00Z"), ZoneOffset.UTC));

        UUID sessionId = useCase.execute(f.paymentId, "asaas-1", "2026-12-22T14:14:00-03:00");

        assertEquals(BookingAttemptStatus.CONSUMED, f.attempt.getStatus());
        assertEquals(sessionId, f.attempt.getSessionId());
        assertEquals("CONFIRMED", f.occupancy.getStatus());
        assertEquals(sessionId, f.payment.getSessionId());
        assertEquals(PaymentStatus.PAID, f.payment.getPaymentStatus());
        assertEquals(Instant.parse("2026-12-22T17:14:00Z"), f.payment.getPaidAt());
        var eventCaptor = forClass(SessionConfirmedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(sessionId, eventCaptor.getValue().sessionId());
        assertEquals(f.attempt.getSpecialistId(), eventCaptor.getValue().specialistId());
        assertEquals(f.attempt.getClientId(), eventCaptor.getValue().clientId());
        assertEquals(f.attempt.getStartAt(), eventCaptor.getValue().startAt());
    }

    @Test
    void missingTimestampCanConfirmBeforeExpiryButCannotResurrectExpiredAttempt() {
        Fixture active = fixture(BookingAttemptStatus.PENDING_PAYMENT, "RESERVED", PaymentStatus.PENDING,
                Instant.parse("2026-12-22T17:20:00Z"));
        when(attempts.findByIdForUpdate(active.attemptId)).thenReturn(Optional.of(active.attempt));
        when(payments.findById(active.paymentId)).thenReturn(Optional.of(active.payment));
        when(payments.findByIdForUpdate(active.paymentId)).thenReturn(Optional.of(active.payment));
        when(occupancies.findByBookingAttemptIdForUpdate(active.attemptId)).thenReturn(Optional.of(active.occupancy));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var beforeExpiry = new ConfirmBookingAttemptUseCase(attempts, payments, occupancies, sessions, eventPublisher,
                Clock.fixed(Instant.parse("2026-12-22T17:17:00Z"), ZoneOffset.UTC));
        assertNotNull(beforeExpiry.execute(active.paymentId, "asaas-2", null));

        Fixture expired = fixture(BookingAttemptStatus.EXPIRED, "EXPIRED", PaymentStatus.CANCELLED,
                Instant.parse("2026-12-22T17:15:00Z"));
        when(attempts.findByIdForUpdate(expired.attemptId)).thenReturn(Optional.of(expired.attempt));
        when(payments.findById(expired.paymentId)).thenReturn(Optional.of(expired.payment));
        when(payments.findByIdForUpdate(expired.paymentId)).thenReturn(Optional.of(expired.payment));
        when(occupancies.findByBookingAttemptIdForUpdate(expired.attemptId)).thenReturn(Optional.of(expired.occupancy));
        var afterExpiry = new ConfirmBookingAttemptUseCase(attempts, payments, occupancies, sessions, eventPublisher,
                Clock.fixed(Instant.parse("2026-12-22T17:17:00Z"), ZoneOffset.UTC));
        assertThrows(IllegalStateException.class, () -> afterExpiry.execute(expired.paymentId, "asaas-3", null));
    }

    @Test
    void dateOnlyPaymentDateUsesProviderPaymentConfirmedEventTimestampForDelayedWebhook() {
        Instant expiresAt = Instant.parse("2026-12-22T17:15:00Z");
        assertTrue(AsaasPaymentConfirmationTime.resolve("2026-12-22", expiresAt).isEmpty());
        assertTrue(AsaasPaymentConfirmationTime.resolve("2026-12-21", expiresAt).orElseThrow().isBefore(expiresAt));

        Fixture timely = fixture(BookingAttemptStatus.EXPIRED, "EXPIRED", PaymentStatus.CANCELLED, expiresAt);
        when(attempts.findByIdForUpdate(timely.attemptId)).thenReturn(Optional.of(timely.attempt));
        when(payments.findById(timely.paymentId)).thenReturn(Optional.of(timely.payment));
        when(payments.findByIdForUpdate(timely.paymentId)).thenReturn(Optional.of(timely.payment));
        when(occupancies.findByBookingAttemptIdForUpdate(timely.attemptId)).thenReturn(Optional.of(timely.occupancy));
        when(sessions.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var useCase = new ConfirmBookingAttemptUseCase(attempts, payments, occupancies, sessions, eventPublisher,
                Clock.fixed(Instant.parse("2026-12-22T17:20:00Z"), ZoneOffset.UTC));

        UUID sessionId = useCase.execute(timely.paymentId, "asaas-timely", "2026-12-22",
                "2026-12-22 14:14:00");

        assertEquals(sessionId, timely.attempt.getSessionId());
        assertEquals(Instant.parse("2026-12-22T17:14:00Z"), timely.payment.getPaidAt());
    }

    @Test
    void dateOnlyPaymentOnExpiryDayIsRejectedWhenProviderEventTimestampIsAfterDeadline() {
        Instant expiresAt = Instant.parse("2026-12-22T17:15:00Z");
        Fixture late = fixture(BookingAttemptStatus.EXPIRED, "EXPIRED", PaymentStatus.CANCELLED, expiresAt);
        when(attempts.findByIdForUpdate(late.attemptId)).thenReturn(Optional.of(late.attempt));
        when(payments.findById(late.paymentId)).thenReturn(Optional.of(late.payment));
        when(payments.findByIdForUpdate(late.paymentId)).thenReturn(Optional.of(late.payment));
        when(occupancies.findByBookingAttemptIdForUpdate(late.attemptId)).thenReturn(Optional.of(late.occupancy));
        var useCase = new ConfirmBookingAttemptUseCase(attempts, payments, occupancies, sessions, eventPublisher,
                Clock.fixed(Instant.parse("2026-12-22T17:20:00Z"), ZoneOffset.UTC));

        assertThrows(IllegalStateException.class, () -> useCase.execute(late.paymentId, "asaas-late",
                "2026-12-22", "2026-12-22 14:16:00"));
        assertNull(late.attempt.getSessionId());
        assertEquals("EXPIRED", late.occupancy.getStatus());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void duplicateConfirmationReturnsExistingSessionWithoutPublishingAnotherEvent() {
        Fixture f = fixture(BookingAttemptStatus.CONSUMED, "CONFIRMED", PaymentStatus.CREATED,
                Instant.parse("2026-12-22T17:15:00Z"));
        UUID existingSessionId = UUID.randomUUID();
        f.attempt.setSessionId(existingSessionId);
        f.payment.confirmBookingSession(existingSessionId, "asaas-existing", Instant.parse("2026-12-22T17:14:00Z"));
        when(payments.findById(f.paymentId)).thenReturn(Optional.of(f.payment));
        var useCase = new ConfirmBookingAttemptUseCase(attempts, payments, occupancies, sessions, eventPublisher,
                Clock.fixed(Instant.parse("2026-12-22T17:17:00Z"), ZoneOffset.UTC));

        assertEquals(existingSessionId, useCase.execute(f.paymentId, "asaas-existing", null));

        verifyNoInteractions(eventPublisher);
        verifyNoInteractions(sessions);
    }

    @Test
    void sameDayFallbackRequiresProviderEventTimestampToMatchFinancialDate() {
        Instant expiresAt = Instant.parse("2026-12-22T17:15:00Z");
        assertTrue(AsaasPaymentConfirmationTime.resolve("2026-12-22", "2026-12-21 14:14:00", expiresAt).isEmpty());
        assertEquals(Instant.parse("2026-12-22T17:14:00Z"), AsaasPaymentConfirmationTime
                .resolve("2026-12-22", "2026-12-22 14:14:00", expiresAt).orElseThrow());
    }

    private Fixture fixture(BookingAttemptStatus status, String occupancyStatus, PaymentStatus paymentStatus, Instant expiresAt) {
        UUID attemptId = UUID.randomUUID(), paymentId = UUID.randomUUID(), clientId = UUID.randomUUID(), specialistId = UUID.randomUUID();
        BookingAttemptEntity attempt = new BookingAttemptEntity(); attempt.setId(attemptId); attempt.setClientId(clientId);
        attempt.setSpecialistId(specialistId); attempt.setStartAt(LocalDateTime.of(2027, 1, 5, 10, 0));
        attempt.setEndAt(LocalDateTime.of(2027, 1, 5, 11, 0)); attempt.setExpiresAt(expiresAt); attempt.setStatus(status);
        ScheduleOccupancyEntity occupancy = new ScheduleOccupancyEntity(); occupancy.setId(UUID.randomUUID());
        occupancy.setBookingAttemptId(attemptId); occupancy.setSpecialistId(specialistId); occupancy.setStatus(occupancyStatus);
        Payment payment = Payment.restore(paymentId, null, attemptId, specialistId, clientId, null, null,
                new PaymentAmounts(new Money(new BigDecimal("20")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("2")), new Money(new BigDecimal("18"))), PaymentMethod.PIX,
                paymentStatus, null, null);
        return new Fixture(attemptId, paymentId, attempt, occupancy, payment);
    }

    private record Fixture(UUID attemptId, UUID paymentId, BookingAttemptEntity attempt,
                           ScheduleOccupancyEntity occupancy, Payment payment) { }
}
