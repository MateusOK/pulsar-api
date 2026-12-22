package com.soupulsar.application.usecase.payment;

import com.soupulsar.application.dto.request.CreatePaymentRequest;
import com.soupulsar.application.dto.response.PaymentProcessedResponse;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.exceptions.InvalidSessionStateForPaymentException;
import com.soupulsar.domain.exceptions.PaymentSplitRuleNotFoundException;
import com.soupulsar.domain.exceptions.SessionNotFoundException;
import com.soupulsar.domain.exceptions.UserNotFoundException;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.payment.PaymentSplitRule;
import com.soupulsar.domain.model.partner.PartnerDiscount;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.model.booking.BookingAttempt;
import com.soupulsar.domain.model.specialist.SpecialistProfile;
import com.soupulsar.domain.model.vo.Money;
import com.soupulsar.domain.model.vo.PaymentAmounts;
import com.soupulsar.domain.model.vo.PaymentSplit;
import com.soupulsar.domain.repository.ClientPartnerBenefitRepository;
import com.soupulsar.domain.repository.PartnerDiscountRepository;
import com.soupulsar.domain.repository.PaymentRepository;
import com.soupulsar.domain.repository.PaymentSplitRuleRepository;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.domain.repository.SpecialistProfileRepository;
import com.soupulsar.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Slf4j
@RequiredArgsConstructor
public class CreatePaymentUseCase {

    private final PaymentRepository paymentRepository;
    private final PaymentSplitRuleRepository paymentSplitRuleRepository;
    private final SpecialistProfileRepository specialistProfileRepository;
    private final UserRepository userRepository;
    private final SessionRepository sessionRepository;
    private final ClientPartnerBenefitRepository benefitRepository;
    private final PartnerDiscountRepository partnerDiscountRepository;
    private final SecurityUtils securityUtils;
    private final ProcessPaymentUseCase processPaymentUseCase;

    public PaymentProcessedResponse execute(CreatePaymentRequest request) {
        UUID clientId = securityUtils.getCurrentUserId();
        validateCreationParams(request.sessionId(), request.specialistId(), clientId);

        SpecialistProfile profile = getSpecialistProfile(request.specialistId());
        Payment payment = createPayment(request, clientId, profile);
        paymentRepository.save(payment);
        logPaymentCreated(payment, clientId);

        // PaymentRepository.save commits the local payment before the external call starts.
        // ProcessPaymentUseCase deliberately does not keep a transaction open across Asaas I/O.
        return processPaymentUseCase.execute(payment.getId());
    }

    public Payment createForBookingAttempt(BookingAttempt attempt, com.soupulsar.domain.model.enums.PaymentMethod paymentMethod) {
        SpecialistProfile profile = getSpecialistProfile(attempt.getSpecialistId());
        Money price = profile.getSessionPrice();
        if (price == null || !price.isPositive()) {
            throw new IllegalArgumentException("Specialist session price must be positive");
        }
        PaymentAmounts amounts = calculatePaymentAmounts(price, attempt.getClientId());
        PaymentSplit split = calculatePaymentSplit(attempt.getSpecialistId(), profile, amounts);
        return Payment.createForBookingAttempt(attempt.getId(), attempt.getSpecialistId(), attempt.getClientId(),
                amounts, split, paymentMethod);
    }

    private Payment createPayment(CreatePaymentRequest request, UUID clientId, SpecialistProfile profile) {
        Money price = profile.getSessionPrice();
        if (price == null || !price.isPositive()) {
            throw new IllegalArgumentException("Specialist session price must be positive");
        }

        PaymentAmounts amounts = calculatePaymentAmounts(price, clientId);
        PaymentSplit split = calculatePaymentSplit(request.specialistId(), profile, amounts);
        return Payment.create(
                request.sessionId(),
                request.specialistId(),
                clientId,
                amounts,
                split,
                request.paymentMethod()
        );
    }

    private PaymentAmounts calculatePaymentAmounts(Money price, UUID clientId) {
        return new PaymentAmounts(price, findApplicableDiscount(price, clientId));
    }

    private Money findApplicableDiscount(Money price, UUID clientId) {
        Instant now = Instant.now();
        for (var benefit : benefitRepository.findActiveByClientId(clientId)) {
            if (!benefit.isValidAt(now)) {
                continue;
            }

            PartnerDiscount discount = partnerDiscountRepository.findById(benefit.getPartnerId()).orElse(null);
            if (discount != null
                    && benefit.getPartnerId().equals(discount.getPartnerId())
                    && discount.isApplicableAt(now)) {
                return discount.calculateDiscount(price, now);
            }
        }
        return Money.zero();
    }

    private PaymentSplit calculatePaymentSplit(UUID specialistId, SpecialistProfile profile, PaymentAmounts amounts) {
        PaymentSplitRule splitRule = getPaymentSplitRule(specialistId, profile);
        Money platformAmount = splitRule.getPlatformPercentage().applyTo(amounts.getFinalAmount());
        Money specialistAmount = amounts.getFinalAmount().subtract(platformAmount);
        return new PaymentSplit(platformAmount, specialistAmount);
    }

    private PaymentSplitRule getPaymentSplitRule(UUID specialistId, SpecialistProfile profile) {
        List<PaymentSplitRule> rules = paymentSplitRuleRepository
                .findActiveApplicableRules(specialistId, profile.getSpecialistType());

        if (rules.isEmpty()) {
            throw new PaymentSplitRuleNotFoundException();
        }

        return rules.stream()
                .min(Comparator.comparingInt(r -> r.getScope().getPriority()))
                .orElseThrow(PaymentSplitRuleNotFoundException::new);
    }

    private SpecialistProfile getSpecialistProfile(UUID specialistId) {
        return specialistProfileRepository.findById(specialistId)
                .orElseThrow(() -> new UserNotFoundException(specialistId));
    }

    private void logPaymentCreated(Payment payment, UUID clientId) {
        log.info(
                "Payment created: paymentId={}, sessionId={}, specialistId={}, clientId={}, finalAmount={}",
                payment.getId(),
                payment.getSessionId(),
                payment.getSpecialistId(),
                clientId,
                payment.getAmounts().getFinalAmount()
        );
    }

    private void validateCreationParams(UUID sessionId, UUID specialistId, UUID clientId) {
        Session session = sessionRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new SessionNotFoundException(sessionId));

        userRepository.findById(specialistId)
                .orElseThrow(() -> new UserNotFoundException(specialistId));

        userRepository.findById(clientId)
                .orElseThrow(() -> new UserNotFoundException(clientId));

        if (!session.isAwaitingPayment()) {
            throw new InvalidSessionStateForPaymentException("Session status invalid for payment");
        }

        if (!session.belongsTo(clientId, specialistId)) {
            throw new IllegalStateException("Session does not belong to users");
        }
    }
}
