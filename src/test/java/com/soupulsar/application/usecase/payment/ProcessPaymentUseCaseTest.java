package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.dto.response.ExternalPaymentResult;
import com.soupulsar.application.dto.response.PaymentProcessedResponse;
import com.soupulsar.application.interfaces.CustomerGateway;
import com.soupulsar.application.interfaces.PaymentGateway;
import com.soupulsar.domain.model.client.ClientProfile;
import com.soupulsar.domain.model.enums.PaymentMethod;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.model.specialist.SpecialistProfile;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.domain.model.vo.Money;
import com.soupulsar.domain.model.vo.PaymentAmounts;
import com.soupulsar.domain.model.vo.PaymentSplit;
import com.soupulsar.domain.repository.ClientProfileRepository;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.domain.repository.SpecialistProfileRepository;
import com.soupulsar.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class ProcessPaymentUseCaseTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ClientProfileRepository clientProfileRepository;

    @Mock
    private SpecialistProfileRepository specialistProfileRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CustomerGateway customerGateway;

    @Mock
    private PaymentGateway paymentGateway;

    @Mock
    private SessionRepository sessionRepository;

    @Mock
    private com.soupulsar.infrastructure.persistence.repository.BookingAttemptJpaRepository bookingAttemptRepository;

    @Mock
    private PaymentStateService paymentStateService;

    @InjectMocks
    private ProcessPaymentUseCase useCase;

    @Test
    void processesPaymentAndReturnsPaymentIdAndAsaasUrl() {
        UUID sessionId = UUID.randomUUID();
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        Payment payment = Payment.create(
                sessionId,
                specialistId,
                clientId,
                new PaymentAmounts(new Money(new BigDecimal("100.00")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("10.00")), new Money(new BigDecimal("90.00"))),
                PaymentMethod.CREDIT_CARD
        );
        User user = mock(User.class);
        ClientProfile clientProfile = mock(ClientProfile.class);
        SpecialistProfile specialistProfile = mock(SpecialistProfile.class);
        Session session = mock(Session.class);
        String paymentUrl = "https://asaas.example/payment/123";
        ExternalPaymentResult externalResult = new ExternalPaymentResult("external-payment-123", paymentUrl);

        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));
        when(userRepository.findById(clientId)).thenReturn(Optional.of(user));
        when(clientProfileRepository.findById(clientId)).thenReturn(Optional.of(clientProfile));
        when(clientProfile.hasExternalCustomerId()).thenReturn(true);
        when(specialistProfileRepository.findById(specialistId)).thenReturn(Optional.of(specialistProfile));
        when(specialistProfile.canReceivePayments()).thenReturn(true);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(paymentGateway.findPaymentByExternalReference(payment.getId().toString())).thenReturn(Optional.empty());
        when(paymentStateService.markExternalCreationMayHaveStarted(payment.getId())).thenReturn(true);
        when(paymentGateway.processPayment(payment, clientProfile, specialistProfile, session)).thenReturn(externalResult);

        PaymentProcessedResponse response = useCase.execute(payment.getId());

        assertEquals(payment.getId(), response.paymentId());
        assertEquals(paymentUrl, response.paymentUrl());
        verify(paymentStateService).recordExternalPending(payment.getId(), externalResult);
        verify(customerGateway, never()).ensureCustomerExists(user, clientProfile);
    }

    @Test
    void recoversExistingAsaasPaymentWithoutCreatingDuplicate(CapturedOutput output) {
        Payment payment = Payment.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                new PaymentAmounts(new Money(new BigDecimal("100.00")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("10.00")), new Money(new BigDecimal("90.00"))),
                PaymentMethod.CREDIT_CARD
        );
        String paymentUrl = "https://asaas.example/payment/recovered";
        ExternalPaymentResult existingResult = new ExternalPaymentResult("external-payment-recovered", paymentUrl);

        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));
        when(paymentGateway.findPaymentByExternalReference(payment.getId().toString()))
                .thenReturn(Optional.of(existingResult));

        PaymentProcessedResponse response = useCase.execute(payment.getId());

        assertEquals(payment.getId(), response.paymentId());
        assertEquals(paymentUrl, response.paymentUrl());
        assertTrue(output.toString().contains("Payment processing started: paymentId=" + payment.getId()));
        assertTrue(output.toString().contains("externalPaymentId=external-payment-recovered"));
        assertFalse(output.toString().contains(paymentUrl));
        verify(paymentStateService).recordExternalPending(payment.getId(), existingResult);
        verify(paymentGateway, never()).processPayment(
                eq(payment),
                any(ClientProfile.class),
                any(SpecialistProfile.class),
                any(Session.class)
        );
    }

    @Test
    void refusesAnotherExternalCreateWhenCreationMayAlreadyBeInFlight() {
        UUID sessionId = UUID.randomUUID();
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        Payment payment = Payment.create(sessionId, specialistId, clientId,
                new PaymentAmounts(new Money(new BigDecimal("100.00")), Money.zero()),
                new PaymentSplit(new Money(new BigDecimal("10.00")), new Money(new BigDecimal("90.00"))),
                PaymentMethod.CREDIT_CARD);
        User user = mock(User.class);
        ClientProfile clientProfile = mock(ClientProfile.class);
        SpecialistProfile specialistProfile = mock(SpecialistProfile.class);
        Session session = mock(Session.class);
        when(paymentRepository.findById(payment.getId())).thenReturn(Optional.of(payment));
        when(paymentGateway.findPaymentByExternalReference(payment.getId().toString())).thenReturn(Optional.empty());
        when(userRepository.findById(clientId)).thenReturn(Optional.of(user));
        when(clientProfileRepository.findById(clientId)).thenReturn(Optional.of(clientProfile));
        when(clientProfile.hasExternalCustomerId()).thenReturn(true);
        when(specialistProfileRepository.findById(specialistId)).thenReturn(Optional.of(specialistProfile));
        when(specialistProfile.canReceivePayments()).thenReturn(true);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(paymentStateService.markExternalCreationMayHaveStarted(payment.getId())).thenReturn(false);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> useCase.execute(payment.getId()));
        verify(paymentGateway, never()).processPayment(eq(payment), any(ClientProfile.class), any(SpecialistProfile.class), any(Session.class));
    }
}
