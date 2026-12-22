package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.dto.response.ExternalPaymentResult;
import com.soupulsar.application.dto.response.PaymentProcessedResponse;
import com.asaas.apisdk.exceptions.ApiError;
import com.soupulsar.application.interfaces.CustomerGateway;
import com.soupulsar.application.interfaces.PaymentGateway;
import com.soupulsar.domain.exceptions.SessionNotFoundException;
import com.soupulsar.domain.model.client.ClientProfile;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.infrastructure.persistence.repository.BookingAttemptJpaRepository;
import com.soupulsar.domain.model.specialist.SpecialistProfile;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.domain.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Optional;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
public class ProcessPaymentUseCase {

    private final PaymentRepository paymentRepository;
    private final ClientProfileRepository clientProfileRepository;
    private final SpecialistProfileRepository specialistProfileRepository;
    private final UserRepository userRepository;
    private final CustomerGateway customerGateway;
    private final PaymentGateway paymentGateway;
    private final SessionRepository sessionRepository;
    private final BookingAttemptJpaRepository bookingAttemptRepository;
    private final PaymentStateService paymentStateService;

    public PaymentProcessedResponse execute(UUID paymentId) {
        Payment payment = getPayment(paymentId);

        if (payment.isPending() && payment.hasExternalPaymentId()) {
            log.info("Payment {} is already processed externally. Returning existing link.", paymentId);
            return new PaymentProcessedResponse(paymentId, payment.getPaymentLink());
        }

        validatePaymentCanBeProcessed(payment);

        return recoverExistingExternalPayment(payment)
                .orElseGet(() -> createExternalPayment(payment));
    }

    private Payment getPayment(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new RuntimeException("Payment not found: " + paymentId));
    }

    private void validatePaymentCanBeProcessed(Payment payment) {
        if (!payment.isCreated()) {
            throw new IllegalStateException("Payment is in invalid state for processing: " + payment.getPaymentStatus());
        }
    }

    private Optional<PaymentProcessedResponse> recoverExistingExternalPayment(Payment payment) {
        // The Asaas create response may have been lost after the charge was created.
        // Reconcile by our stable local UUID before issuing another create request.
        Optional<ExternalPaymentResult> existingPayment = paymentGateway
                .findPaymentByExternalReference(payment.getId().toString());
        if (existingPayment.isEmpty()) {
            return Optional.empty();
        }

        ExternalPaymentResult result = existingPayment.get();
        saveAsPending(payment, result);
        log.info("Recovered existing Asaas payment for local payment {}: {}", payment.getId(), result.externalReference());
        return Optional.of(new PaymentProcessedResponse(payment.getId(), result.paymentUrl()));
    }

    private PaymentProcessedResponse createExternalPayment(Payment payment) {
        User user = userRepository.findById(payment.getClientId())
                .orElseThrow(() -> new RuntimeException("User not found: " + payment.getClientId()));
        ClientProfile clientProfile = clientProfileRepository.findById(payment.getClientId())
                .orElseThrow(() -> new RuntimeException("Client not found: " + payment.getClientId()));
        SpecialistProfile specialistProfile = specialistProfileRepository.findById(payment.getSpecialistId())
                .orElseThrow(() -> new RuntimeException("Specialist not found: " + payment.getSpecialistId()));
        java.time.LocalDateTime appointmentStart;
        Session existingSession = null;
        if (payment.getSessionId() != null) {
            existingSession = sessionRepository.findBySessionId(payment.getSessionId())
                    .orElseThrow(() -> new SessionNotFoundException(payment.getSessionId()));
            appointmentStart = existingSession.getStartAt();
        } else {
            var attempt = bookingAttemptRepository.findById(payment.getBookingAttemptId())
                    .orElseThrow(() -> new IllegalStateException("Booking attempt not found for payment " + payment.getId()));
            appointmentStart = attempt.getStartAt();
        }

        validateSpecialistCanReceivePayments(specialistProfile);
        ensureExternalCustomerExists(user, clientProfile);

        if (!paymentStateService.markExternalCreationMayHaveStarted(payment.getId())) {
            throw new IllegalStateException("Payment creation may already be in progress; reconcile the Asaas payment before retrying");
        }
        ExternalPaymentResult externalResult = processPaymentSafely(payment, clientProfile, specialistProfile, appointmentStart, existingSession);
        saveAsPending(payment, externalResult);
        log.info("Payment {} processed successfully. ExternalId: {}", payment.getId(), externalResult.externalReference());

        return new PaymentProcessedResponse(payment.getId(), externalResult.paymentUrl());
    }

    private void validateSpecialistCanReceivePayments(SpecialistProfile specialistProfile) {
        if (!specialistProfile.canReceivePayments()) {
            log.error("Specialist {} cannot receive payments. Aborting payment processing.", specialistProfile.getUserId());
            throw new IllegalStateException("Specialist cannot receive payments");
        }
    }

    private void ensureExternalCustomerExists(User user, ClientProfile clientProfile) {
        if (!clientProfile.hasExternalCustomerId()) {
            log.info("Client {} does not have an external customer ID. Creating customer in payment gateway.", clientProfile.getUserId());
            String customerId = customerGateway.ensureCustomerExists(user, clientProfile);
            clientProfile.attachExternalCustomerId(customerId);
            clientProfileRepository.save(clientProfile);
        }
    }

    private ExternalPaymentResult processPaymentSafely(
            Payment payment,
            ClientProfile clientProfile,
            SpecialistProfile specialistProfile,
            java.time.LocalDateTime appointmentStart,
            Session existingSession
    ) {
        try {
            return existingSession != null
                    ? paymentGateway.processPayment(payment, clientProfile, specialistProfile, existingSession)
                    : paymentGateway.processPayment(payment, clientProfile, specialistProfile, appointmentStart);
        } catch (RuntimeException exception) {
            markFailedIfRejectedByClient(payment, exception);
            throw exception;
        }
    }

    private void markFailedIfRejectedByClient(Payment payment, RuntimeException exception) {
        if (isConfirmedClientRejection(exception)) {
            paymentStateService.recordDefinitiveCreationFailure(payment.getId());
            log.info("Asaas rejected creation for payment {}", payment.getId());
        }
    }

    private void saveAsPending(Payment payment, ExternalPaymentResult externalResult) {
        paymentStateService.recordExternalPending(payment.getId(), externalResult);
    }

    private boolean isConfirmedClientRejection(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ApiError apiError) {
                return apiError.getStatus() != null
                        && apiError.getStatus() >= 400
                        && apiError.getStatus() < 500;
            }
        }
        return false;
    }
}
