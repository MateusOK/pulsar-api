package com.soupulsar.infrastructure.gateway.asaas;

import com.asaas.apisdk.models.PaymentRefundRequestDto;
import com.asaas.apisdk.models.PaymentSaveRequestBillingType;
import com.asaas.apisdk.models.PaymentSaveRequestDto;
import com.asaas.apisdk.models.PaymentSplitRequestDto;
import com.soupulsar.application.dto.response.ExternalPaymentResult;
import com.soupulsar.application.interfaces.PaymentGateway;
import com.soupulsar.domain.model.client.ClientProfile;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.model.specialist.SpecialistProfile;
import com.soupulsar.infrastructure.gateway.asaas.client.AsaasClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class AsaasPaymentGateway implements PaymentGateway {

    private final AsaasClient asaasSdk;
    private final Clock clock;

    @Override
    public ExternalPaymentResult processPayment(Payment payment, ClientProfile client, SpecialistProfile specialist, Session session) {
        return processPayment(payment, client, specialist, session.getStartAt());
    }

    @Override
    public ExternalPaymentResult processPayment(Payment payment, ClientProfile client, SpecialistProfile specialist, java.time.LocalDateTime appointmentStart) {

        try {
            var split = buildPaymentSplitRequest(payment, specialist);
            var paymentRequest = buildPaymentRequest(payment, client, split, appointmentStart);
            var paymentResponse = asaasSdk.createPayment(paymentRequest);
            return new ExternalPaymentResult(paymentResponse.id(), paymentResponse.invoiceUrl());
        }
        catch (Exception e) {
            log.error("Failed to process payment in Asaas for payment {}", payment.getId(), e);
            throw new RuntimeException("Failed to process payment in Asaas", e);
        }
    }

    @Override
    public Optional<ExternalPaymentResult> findPaymentByExternalReference(String externalReference) {
        try {
            List<com.soupulsar.infrastructure.gateway.asaas.dto.PaymentDetailResponse> matches =
                    asaasSdk.findPaymentsByExternalReference(externalReference);
            if (matches.size() > 1) {
                throw new IllegalStateException("Multiple Asaas payments found for external reference " + externalReference);
            }
            return matches.stream()
                    .findFirst()
                    .map(payment -> new ExternalPaymentResult(payment.id(), payment.paymentLink()));
        } catch (Exception e) {
            log.error("Failed to find Asaas payment for external reference {}", externalReference, e);
            throw new RuntimeException("Failed to find payment in Asaas by external reference", e);
        }
    }

    @Override
    public String retrieveSinglePaymentLink(String paymentExternalReference) {
        try {
            var response = asaasSdk.retrieveSinglePayment(paymentExternalReference);
            return response.paymentLink();
        } catch (Exception e) {
            log.error("Failed to retrieve payment link from Asaas for payment reference {}", paymentExternalReference, e);
            throw new RuntimeException("Failed to retrieve payment link from Asaas", e);
        }
    }

    @Override
    public void refundPayment(String paymentExternalReference, Double amount) {
        try {
            var refundRequest = buildPaymentRefundRequest(amount);
            asaasSdk.refundPayment(paymentExternalReference, refundRequest);
        } catch (Exception e) {
            log.error("Failed to refund payment in Asaas for payment reference {}", paymentExternalReference, e);
            throw new RuntimeException("Failed to refund payment in Asaas", e);
        }
    }

    @Override
    public void cancelPayment(String paymentExternalPaymentId) {
        asaasSdk.cancelPayment(paymentExternalPaymentId);
    }

    @Override
    public String retrievePaymentStatus(String paymentExternalPaymentId) {
        return asaasSdk.retrieveSinglePayment(paymentExternalPaymentId).status();
    }

    @Override
    public boolean isPaymentRefunded(String paymentExternalPaymentId) {
        return asaasSdk.retrieveSinglePayment(paymentExternalPaymentId).refunded();
    }

    @Override
    public boolean hasRefundOperation(String paymentExternalPaymentId) {
        return asaasSdk.retrieveSinglePayment(paymentExternalPaymentId).hasRefundOperation();
    }

    private PaymentSaveRequestDto buildPaymentRequest(Payment payment, ClientProfile client, PaymentSplitRequestDto split, java.time.LocalDateTime appointmentStart) {

        LocalDate dueDate = appointmentStart.minusHours(24).toLocalDate();
        if (dueDate.isBefore(LocalDate.now(clock))) {
            dueDate = LocalDate.now(clock).plusDays(1);
        }
        return PaymentSaveRequestDto.builder()
                .customer(client.getExternalCustomerId())
                .billingType(PaymentSaveRequestBillingType.fromValue(payment.getPaymentMethod().toString()))
                .value(payment.getAmounts().getFinalAmount().toDouble())
                .externalReference(payment.getId().toString())
                .split(List.of(split))
                .dueDate(dueDate.toString())
                .build();
    }

    private PaymentSplitRequestDto buildPaymentSplitRequest(Payment payment, SpecialistProfile specialist) {
        return PaymentSplitRequestDto.builder()
                .walletId(specialist.getExternalPayoutAccountId())
                .fixedValue(payment.getSplit().getSpecialistAmount().toDouble())
                .build();
    }

    private PaymentRefundRequestDto buildPaymentRefundRequest(Double amount) {
        return PaymentRefundRequestDto.builder()
                .value(amount)
                .description("Session cancelled by specialist.")
                .build();
    }
}
