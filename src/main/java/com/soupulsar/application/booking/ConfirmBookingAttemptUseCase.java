package com.soupulsar.application.booking;

import com.soupulsar.domain.event.SessionConfirmedEvent;
import com.soupulsar.domain.model.enums.BookingAttemptStatus;
import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.infrastructure.persistence.repository.BookingAttemptJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConfirmBookingAttemptUseCase {
    private final BookingAttemptJpaRepository attempts;
    private final PaymentRepository payments;
    private final ScheduleOccupancyJpaRepository occupancies;
    private final SessionRepository sessions;
    private final ApplicationEventPublisher eventPublisher;
    private final java.time.Clock clock;

    @Transactional
    public UUID execute(UUID paymentId, String externalPaymentId, String asaasConfirmedDate) {
        return execute(paymentId, externalPaymentId, asaasConfirmedDate, null);
    }

    @Transactional
    public UUID execute(UUID paymentId, String externalPaymentId, String asaasConfirmedDate,
                        String paymentConfirmedEventCreatedAt) {
        var unlockedPayment = payments.findById(paymentId).orElseThrow();
        UUID attemptId = unlockedPayment.getBookingAttemptId();
        if (attemptId == null && unlockedPayment.getSessionId() != null) return unlockedPayment.getSessionId();
        var attempt = attempts.findByIdForUpdate(attemptId).orElseThrow();
        var payment = payments.findByIdForUpdate(paymentId).orElseThrow();
        var occupancy = occupancies.findByBookingAttemptIdForUpdate(attemptId).orElseThrow();
        java.time.Instant financialConfirmedAt = AsaasPaymentConfirmationTime
                .resolve(asaasConfirmedDate, paymentConfirmedEventCreatedAt, attempt.getExpiresAt()).orElse(null);

        if (payment.getPaymentStatus() == PaymentStatus.PAID && attempt.getStatus() == BookingAttemptStatus.CONSUMED) {
            return payment.getSessionId();
        }
        boolean reserved = attempt.getStatus() == BookingAttemptStatus.PENDING_PAYMENT && "RESERVED".equals(occupancy.getStatus());
        boolean expiredButTimely = attempt.getStatus() == BookingAttemptStatus.EXPIRED && "EXPIRED".equals(occupancy.getStatus())
                && financialConfirmedAt != null && !financialConfirmedAt.isAfter(attempt.getExpiresAt());
        if (!reserved && !expiredButTimely) {
            throw new BookingAttemptNotConfirmableException("Booking attempt is no longer confirmable");
        }
        if (financialConfirmedAt != null && financialConfirmedAt.isAfter(attempt.getExpiresAt())) {
            throw new BookingAttemptNotConfirmableException("Payment was confirmed after the booking attempt expired");
        }
        if (!clock.instant().isBefore(attempt.getExpiresAt()) && financialConfirmedAt == null) {
            throw new BookingAttemptNotConfirmableException("Booking attempt has expired");
        }
        if (payment.getPaymentStatus() != PaymentStatus.CREATED && payment.getPaymentStatus() != PaymentStatus.PENDING
                && payment.getPaymentStatus() != PaymentStatus.OVERDUE && payment.getPaymentStatus() != PaymentStatus.CANCELLED) {
            throw new BookingAttemptNotConfirmableException("Payment cannot confirm booking from status " + payment.getPaymentStatus());
        }

        Session session = Session.confirmed(attempt.getSpecialistId(), attempt.getClientId(), attempt.getStartAt(), attempt.getEndAt());
        sessions.save(session);
        attempt.setStatus(BookingAttemptStatus.CONSUMED);
        attempt.setSessionId(session.getSessionId());
        occupancy.setStatus("CONFIRMED");
        occupancy.setBookingAttemptId(null);
        occupancy.setSessionId(session.getSessionId());
        payment.confirmBookingSession(session.getSessionId(), externalPaymentId,
                financialConfirmedAt == null ? clock.instant() : financialConfirmedAt);
        payments.save(payment);
        eventPublisher.publishEvent(new SessionConfirmedEvent(session));
        return session.getSessionId();
    }
}
