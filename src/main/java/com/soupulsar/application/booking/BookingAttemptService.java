package com.soupulsar.application.booking;

import com.soupulsar.application.session.shared.SessionAvailabilityChecker;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.exceptions.UserNotFoundException;
import com.soupulsar.domain.model.enums.BookingAttemptStatus;
import com.soupulsar.domain.model.enums.UserRole;
import com.soupulsar.domain.model.enums.UserStatus;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.infrastructure.persistence.entity.booking.BookingAttemptEntity;
import com.soupulsar.infrastructure.persistence.entity.booking.ScheduleOccupancyEntity;
import com.soupulsar.infrastructure.persistence.repository.BookingAttemptJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.PaymentProcessingJobJpaRepository;
import com.soupulsar.infrastructure.persistence.repository.UserJpaRepository;
import com.soupulsar.infrastructure.persistence.entity.payment.PaymentProcessingJobEntity;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.application.usecase.payment.CreatePaymentUseCase;
import com.soupulsar.domain.model.booking.BookingAttempt;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.enums.PaymentMethod;
import com.soupulsar.domain.model.enums.PaymentStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingAttemptService {
    private final BookingAttemptJpaRepository attemptRepository;
    private final ScheduleOccupancyJpaRepository occupancyRepository;
    private final com.soupulsar.domain.repository.UserRepository userRepository;
    private final SecurityUtils securityUtils;
    private final SessionAvailabilityChecker availabilityChecker;
    private final Clock clock;
    private final CreatePaymentUseCase createPaymentUseCase;
    private final PaymentRepository paymentRepository;
    private final PaymentProcessingJobJpaRepository jobRepository;
    private final UserJpaRepository userJpaRepository;

    @Value("${app.booking.reservation-ttl:PT15M}")
    private Duration reservationTtl;

    @Transactional
    public BookingAttemptResponse start(StartBookingAttemptRequest request, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency-Key is required");
        }
        UUID clientId = securityUtils.getCurrentUserId();
        userJpaRepository.findByUserIdForUpdate(clientId)
                .orElseThrow(() -> new UserNotFoundException(clientId));
        String requestHash = hash(request);
        var existing = attemptRepository.findByClientIdAndIdempotencyKey(clientId, idempotencyKey);
        if (existing.isPresent()) {
            BookingAttemptEntity attempt = existing.get();
            if (!attempt.getRequestHash().equals(requestHash)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key was used with different booking data");
            }
            log.info("Reusing booking attempt for idempotent request: bookingAttemptId={}, status={}",
                    attempt.getId(), attempt.getStatus());
            return response(attempt);
        }

        userRepository.findById(clientId).orElseThrow(() -> new UserNotFoundException(clientId));
        User specialist = userRepository.findById(request.specialistId())
                .orElseThrow(() -> new UserNotFoundException(request.specialistId()));
        if (specialist.getRole() != UserRole.SPECIALIST || specialist.getStatus() != UserStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The requested user is not an active specialist");
        }
        availabilityChecker.validate(request.specialistId(), request.startAt(), request.endAt(), null);

        Instant now = clock.instant();
        UUID attemptId = UUID.randomUUID();
        BookingAttemptEntity attempt = new BookingAttemptEntity();
        attempt.setId(attemptId);
        attempt.setClientId(clientId);
        attempt.setSpecialistId(request.specialistId());
        attempt.setStartAt(request.startAt());
        attempt.setEndAt(request.endAt());
        attempt.setStatus(BookingAttemptStatus.PENDING_PAYMENT);
        attempt.setExpiresAt(now.plus(reservationTtl));
        attempt.setIdempotencyKey(idempotencyKey);
        attempt.setRequestHash(requestHash);
        attemptRepository.save(attempt);
        log.info("Booking attempt created in transaction: bookingAttemptId={}, status={}", attemptId, attempt.getStatus());

        ScheduleOccupancyEntity occupancy = new ScheduleOccupancyEntity();
        occupancy.setId(UUID.randomUUID());
        occupancy.setSpecialistId(request.specialistId());
        occupancy.setStartAt(request.startAt());
        occupancy.setEndAt(request.endAt());
        occupancy.setStatus("RESERVED");
        occupancy.setBookingAttemptId(attemptId);
        try {
            occupancyRepository.saveAndFlush(occupancy);
        } catch (DataIntegrityViolationException conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The requested time slot is no longer available", conflict);
        }
        BookingAttempt domainAttempt = BookingAttempt.restore(attemptId, clientId, request.specialistId(),
                request.startAt(), request.endAt(), attempt.getExpiresAt(), idempotencyKey, requestHash,
                BookingAttemptStatus.PENDING_PAYMENT);
        Payment payment = createPaymentUseCase.createForBookingAttempt(domainAttempt, request.paymentMethod());
        paymentRepository.save(payment);
        PaymentProcessingJobEntity job = new PaymentProcessingJobEntity();
        job.setId(UUID.randomUUID());
        job.setPaymentId(payment.getId());
        job.setStatus("QUEUED");
        job.setAttempts(0);
        job.setAvailableAt(now);
        job.setCreatedAt(now);
        job.setUpdatedAt(now);
        jobRepository.save(job);
        log.info("Payment processing job queued in transaction: bookingAttemptId={}, paymentId={}, jobId={}",
                attemptId, payment.getId(), job.getId());
        return new BookingAttemptResponse(attemptId, payment.getId(), null, BookingAttemptStatus.PENDING_PAYMENT,
                PaymentStatus.CREATED, null, attempt.getExpiresAt());
    }

    @Transactional
    public BookingAttemptResponse startLegacyScheduleRequest(UUID requestedClientId, UUID specialistId,
                                                             java.time.LocalDateTime startAt,
                                                             java.time.LocalDateTime endAt,
                                                             String idempotencyKey) {
        UUID authenticatedClientId = securityUtils.getCurrentUserId();
        if (requestedClientId != null && !requestedClientId.equals(authenticatedClientId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Client ID must match the authenticated user");
        }
        return start(new StartBookingAttemptRequest(specialistId, startAt, endAt, PaymentMethod.PIX), idempotencyKey);
    }

    @Transactional(readOnly = true)
    public BookingAttemptResponse get(UUID id) {
        UUID clientId = securityUtils.getCurrentUserId();
        BookingAttemptEntity attempt = attemptRepository.findById(id)
                .filter(value -> value.getClientId().equals(clientId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return response(attempt);
    }

    private BookingAttemptResponse response(BookingAttemptEntity attempt) {
        var payment = paymentRepository.findByBookingAttemptId(attempt.getId());
        if (payment.isEmpty() && attempt.getSessionId() != null) payment = paymentRepository.findBySessionId(attempt.getSessionId());
        return payment
                .map(value -> new BookingAttemptResponse(attempt.getId(), value.getId(), attempt.getSessionId(), attempt.getStatus(),
                        value.getPaymentStatus(), value.getPaymentLink(), attempt.getExpiresAt()))
                .orElse(new BookingAttemptResponse(attempt.getId(), null, attempt.getSessionId(), attempt.getStatus(), null, null, attempt.getExpiresAt()));
    }

    private String hash(StartBookingAttemptRequest request) {
        try {
            String canonical = request.specialistId() + "|" + request.startAt() + "|" + request.endAt() + "|" + request.paymentMethod();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
