package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.dto.request.CreatePaymentRequest;
import com.soupulsar.application.dto.response.PaymentProcessedResponse;
import com.soupulsar.domain.exceptions.PaymentSplitRuleNotFoundException;
import com.soupulsar.domain.exceptions.UserNotFoundException;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.payment.PaymentSplitRule;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.model.specialist.SpecialistProfile;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.domain.model.partner.ClientPartnerBenefit;
import com.soupulsar.domain.model.partner.PartnerDiscount;
import com.soupulsar.domain.model.vo.Money;
import com.soupulsar.domain.model.vo.Percentage;
import com.soupulsar.domain.repository.*;
import com.soupulsar.domain.model.enums.PaymentMethod;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreatePaymentUseCaseTest {

    private void stubValidContext(UUID sessionId, UUID specialistId, UUID clientId, Money price, Money finalAmount) {
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        Session session = mock(Session.class);
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(session.isAwaitingPayment()).thenReturn(true);
        when(session.belongsTo(clientId, specialistId)).thenReturn(true);
        when(userRepository.findById(specialistId)).thenReturn(Optional.of(mock(User.class)));
        when(userRepository.findById(clientId)).thenReturn(Optional.of(mock(User.class)));
        SpecialistProfile profile = mock(SpecialistProfile.class);
        when(specialistProfileRepository.findById(specialistId)).thenReturn(Optional.of(profile));
        when(profile.getSessionPrice()).thenReturn(price);
        when(profile.getSpecialistType()).thenReturn(com.soupulsar.domain.model.enums.SpecialistType.PSICOLOGO);
        PaymentSplitRule rule = mock(PaymentSplitRule.class);
        Percentage splitPercentage = mock(Percentage.class);
        when(rule.getPlatformPercentage()).thenReturn(splitPercentage);
        when(splitPercentage.applyTo(finalAmount)).thenReturn(new Money(new BigDecimal("9.00")));
        when(paymentSplitRuleRepository.findActiveApplicableRules(eq(specialistId), any())).thenReturn(List.of(rule));
    }

    @Test
    void appliesPartnerDiscountToSpecialistPrice() {
        UUID sessionId = UUID.randomUUID(), specialistId = UUID.randomUUID(), clientId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        Money price = new Money(new BigDecimal("100.00"));
        stubValidContext(sessionId, specialistId, clientId, price, new Money(new BigDecimal("90.00")));
        when(benefitRepository.findActiveByClientId(clientId)).thenReturn(List.of(
                ClientPartnerBenefit.restore(UUID.randomUUID(), clientId, partnerId, Instant.now().minusSeconds(60), true)));
        when(partnerDiscountRepository.findById(partnerId)).thenReturn(Optional.of(PartnerDiscount.restore(
                UUID.randomUUID(), partnerId, new Percentage(new BigDecimal("10.00")), true, Instant.now().plusSeconds(3600))));

        useCase.execute(new CreatePaymentRequest(sessionId, specialistId, PaymentMethod.CREDIT_CARD));

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        assertEquals(new Money(new BigDecimal("100.00")), captor.getValue().getAmounts().getOriginalAmount());
        assertEquals(new Money(new BigDecimal("10.00")), captor.getValue().getAmounts().getDiscountAmount());
        assertEquals(new Money(new BigDecimal("90.00")), captor.getValue().getAmounts().getFinalAmount());
    }

    @Test
    void ignoresExpiredPartnerDiscount() {
        UUID sessionId = UUID.randomUUID(), specialistId = UUID.randomUUID(), clientId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        Money price = new Money(new BigDecimal("100.00"));
        stubValidContext(sessionId, specialistId, clientId, price, price);
        when(benefitRepository.findActiveByClientId(clientId)).thenReturn(List.of(
                ClientPartnerBenefit.restore(UUID.randomUUID(), clientId, partnerId, Instant.now().minusSeconds(60), true)));
        when(partnerDiscountRepository.findById(partnerId)).thenReturn(Optional.of(PartnerDiscount.restore(
                UUID.randomUUID(), partnerId, new Percentage(new BigDecimal("10.00")), true, Instant.now().minusSeconds(1))));

        useCase.execute(new CreatePaymentRequest(sessionId, specialistId, PaymentMethod.CREDIT_CARD));

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        assertEquals(Money.zero(), captor.getValue().getAmounts().getDiscountAmount());
        assertEquals(price, captor.getValue().getAmounts().getFinalAmount());
    }

    @Test
    void inactiveBenefitDoesNotApplyDiscount() {
        UUID sessionId = UUID.randomUUID(), specialistId = UUID.randomUUID(), clientId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        Money price = new Money(new BigDecimal("100.00"));
        stubValidContext(sessionId, specialistId, clientId, price, price);
        when(benefitRepository.findActiveByClientId(clientId)).thenReturn(List.of(
                ClientPartnerBenefit.restore(UUID.randomUUID(), clientId, partnerId, Instant.now().minusSeconds(60), false)));

        useCase.execute(new CreatePaymentRequest(sessionId, specialistId, PaymentMethod.CREDIT_CARD));

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        assertEquals(Money.zero(), captor.getValue().getAmounts().getDiscountAmount());
        assertEquals(price, captor.getValue().getAmounts().getFinalAmount());
        verify(partnerDiscountRepository, never()).findById(any());
    }

    @Test
    void benefitActivatedInFutureDoesNotApplyDiscount() {
        UUID sessionId = UUID.randomUUID(), specialistId = UUID.randomUUID(), clientId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        Money price = new Money(new BigDecimal("100.00"));
        stubValidContext(sessionId, specialistId, clientId, price, price);
        when(benefitRepository.findActiveByClientId(clientId)).thenReturn(List.of(
                ClientPartnerBenefit.restore(UUID.randomUUID(), clientId, partnerId, Instant.now().plusSeconds(3600), true)));

        useCase.execute(new CreatePaymentRequest(sessionId, specialistId, PaymentMethod.CREDIT_CARD));

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        assertEquals(Money.zero(), captor.getValue().getAmounts().getDiscountAmount());
        assertEquals(price, captor.getValue().getAmounts().getFinalAmount());
        verify(partnerDiscountRepository, never()).findById(any());
    }

    @Test
    void ignoresDiscountOwnedByAnotherPartner() {
        UUID sessionId = UUID.randomUUID(), specialistId = UUID.randomUUID(), clientId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        Money price = new Money(new BigDecimal("100.00"));
        stubValidContext(sessionId, specialistId, clientId, price, price);
        when(benefitRepository.findActiveByClientId(clientId)).thenReturn(List.of(
                ClientPartnerBenefit.restore(UUID.randomUUID(), clientId, partnerId, Instant.now().minusSeconds(60), true)));
        when(partnerDiscountRepository.findById(partnerId)).thenReturn(Optional.of(PartnerDiscount.restore(
                UUID.randomUUID(), UUID.randomUUID(), new Percentage(new BigDecimal("10.00")), true, Instant.now().plusSeconds(3600))));

        useCase.execute(new CreatePaymentRequest(sessionId, specialistId, PaymentMethod.CREDIT_CARD));

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        assertEquals(Money.zero(), captor.getValue().getAmounts().getDiscountAmount());
        assertEquals(price, captor.getValue().getAmounts().getFinalAmount());
    }

    @Test
    void rejectsInvalidSpecialistPrice() {
        UUID sessionId = UUID.randomUUID(), specialistId = UUID.randomUUID(), clientId = UUID.randomUUID();
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        Session session = mock(Session.class);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(session.isAwaitingPayment()).thenReturn(true);
        when(session.belongsTo(clientId, specialistId)).thenReturn(true);
        when(userRepository.findById(specialistId)).thenReturn(Optional.of(mock(User.class)));
        when(userRepository.findById(clientId)).thenReturn(Optional.of(mock(User.class)));
        SpecialistProfile profile = mock(SpecialistProfile.class);
        when(specialistProfileRepository.findById(specialistId)).thenReturn(Optional.of(profile));
        when(profile.getSessionPrice()).thenReturn(Money.zero());

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(new CreatePaymentRequest(sessionId, specialistId, PaymentMethod.CREDIT_CARD)));
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void doesNotApplyDuplicatePartnerBenefitsMoreThanOnce() {
        UUID sessionId = UUID.randomUUID(), specialistId = UUID.randomUUID(), clientId = UUID.randomUUID();
        UUID partnerId = UUID.randomUUID();
        Money price = new Money(new BigDecimal("100.00"));
        stubValidContext(sessionId, specialistId, clientId, price, new Money(new BigDecimal("90.00")));
        when(benefitRepository.findActiveByClientId(clientId)).thenReturn(List.of(
                ClientPartnerBenefit.restore(UUID.randomUUID(), clientId, partnerId, Instant.now().minusSeconds(60), true),
                ClientPartnerBenefit.restore(UUID.randomUUID(), clientId, partnerId, Instant.now().minusSeconds(30), true)));
        when(partnerDiscountRepository.findById(partnerId)).thenReturn(Optional.of(PartnerDiscount.restore(
                UUID.randomUUID(), partnerId, new Percentage(new BigDecimal("10.00")), true, Instant.now().plusSeconds(3600))));

        useCase.execute(new CreatePaymentRequest(sessionId, specialistId, PaymentMethod.CREDIT_CARD));

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        assertEquals(new Money(new BigDecimal("10.00")), captor.getValue().getAmounts().getDiscountAmount());
        assertEquals(new Money(new BigDecimal("90.00")), captor.getValue().getAmounts().getFinalAmount());
    }

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentSplitRuleRepository paymentSplitRuleRepository;

    @Mock
    private SpecialistProfileRepository specialistProfileRepository;

    @Mock
    private SessionRepository sessionRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ClientPartnerBenefitRepository benefitRepository;

    @Mock
    private PartnerDiscountRepository partnerDiscountRepository;

    @Mock
    private ProcessPaymentUseCase processPaymentUseCase;

    @Mock
    private com.soupulsar.application.utils.SecurityUtils securityUtils;

    @InjectMocks
    private CreatePaymentUseCase useCase;

    @Test
    void ShouldSavePaymentWhenRequestIsValid() {
        UUID sessionId = UUID.randomUUID();
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();

        CreatePaymentRequest request = new CreatePaymentRequest(
                sessionId,
                specialistId,
                PaymentMethod.CREDIT_CARD
        );

        Session session = mock(Session.class);
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(session.isAwaitingPayment()).thenReturn(true);
        when(session.belongsTo(clientId, specialistId)).thenReturn(true);

        User specialistUser = mock(User.class);
        User clientUser = mock(User.class);
        when(userRepository.findById(specialistId)).thenReturn(Optional.of(specialistUser));
        when(userRepository.findById(clientId)).thenReturn(Optional.of(clientUser));

        SpecialistProfile profile = mock(SpecialistProfile.class);
        when(specialistProfileRepository.findById(specialistId)).thenReturn(Optional.of(profile));
        when(profile.getSessionPrice()).thenReturn(new Money(new BigDecimal("100.00")));
        when(profile.getSpecialistType()).thenReturn(com.soupulsar.domain.model.enums.SpecialistType.PSICOLOGO);

        PaymentSplitRule rule = mock(PaymentSplitRule.class);
        Percentage percentage = mock(Percentage.class);
        when(rule.getPlatformPercentage()).thenReturn(percentage);

        Money finalAmount = new Money(new BigDecimal("100.00"));
        Money platformAmount = new Money(new BigDecimal("9.00"));
        when(percentage.applyTo((finalAmount))).thenReturn(platformAmount);

        when(paymentSplitRuleRepository.findActiveApplicableRules(eq(specialistId), any()))
                .thenReturn(List.of(rule));

        when(benefitRepository.findActiveByClientId(clientId)).thenReturn(List.of());
        String paymentUrl = "https://asaas.example/payment/123";
        when(processPaymentUseCase.execute(any(UUID.class)))
                .thenAnswer(invocation -> new PaymentProcessedResponse(invocation.getArgument(0), paymentUrl));
        PaymentProcessedResponse result = useCase.execute(request);

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, times(1)).save(captor.capture());

        Payment saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(new PaymentProcessedResponse(saved.getId(), paymentUrl), result);
    }

    @Test
    void ShouldThrowUserNotFoundWhenSpecialistNotFound() {
        UUID sessionId = UUID.randomUUID();
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();

        CreatePaymentRequest request = new CreatePaymentRequest(
                sessionId,
                specialistId,
                PaymentMethod.CREDIT_CARD
        );

        Session session = mock(Session.class);
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));

        when(userRepository.findById(specialistId)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> useCase.execute(request));
        verify(paymentRepository, never()).save(any());
    }

    @Test
    void ShouldThrowPaymentSplitRuleNotFoundWhenNoRules() {
        UUID sessionId = UUID.randomUUID();
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();

        CreatePaymentRequest request = new CreatePaymentRequest(
                sessionId,
                specialistId,
                PaymentMethod.CREDIT_CARD
        );

        Session session = mock(Session.class);
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(session.isAwaitingPayment()).thenReturn(true);
        when(session.belongsTo(clientId, specialistId)).thenReturn(true);

        SpecialistProfile profile = mock(SpecialistProfile.class);
        when(specialistProfileRepository.findById(specialistId)).thenReturn(Optional.of(profile));
        when(profile.getSessionPrice()).thenReturn(new Money(new BigDecimal("100.00")));
        when(profile.getSpecialistType()).thenReturn(com.soupulsar.domain.model.enums.SpecialistType.PSICOLOGO);
        when(benefitRepository.findActiveByClientId(clientId)).thenReturn(List.of());

        User specialistUser = mock(User.class);
        User clientUser = mock(User.class);
        when(userRepository.findById(specialistId)).thenReturn(Optional.of(specialistUser));
        when(userRepository.findById(clientId)).thenReturn(Optional.of(clientUser));

        when(paymentSplitRuleRepository.findActiveApplicableRules(eq(specialistId), any()))
                .thenReturn(List.of());

        assertThrows(PaymentSplitRuleNotFoundException.class, () -> useCase.execute(request));
        verify(paymentRepository, never()).save(any());
    }
}
