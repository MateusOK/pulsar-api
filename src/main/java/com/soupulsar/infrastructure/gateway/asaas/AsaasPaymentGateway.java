package com.soupulsar.infrastructure.gateway.asaas;

import com.asaas.apisdk.exceptions.ApiError;
import com.asaas.apisdk.models.PaymentCallbackRequestDto;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
public class AsaasPaymentGateway implements PaymentGateway {

    private final AsaasClient asaasSdk;
    private final Clock clock;
    private final String frontendBaseUrl;

    public AsaasPaymentGateway(AsaasClient asaasSdk, Clock clock,
                               @Value("${app.frontend.url}") String frontendBaseUrl) {
        if (frontendBaseUrl == null || frontendBaseUrl.isBlank()) {
            throw new IllegalArgumentException("app.frontend.url must not be null or blank");
        }
        String normalizedBaseUrl = frontendBaseUrl.trim().replaceFirst("/+$", "");
        if (normalizedBaseUrl.isEmpty()) {
            throw new IllegalArgumentException("app.frontend.url must not be blank");
        }
        this.asaasSdk = asaasSdk;
        this.clock = clock;
        this.frontendBaseUrl = normalizedBaseUrl;
    }

    @Override
    public ExternalPaymentResult processPayment(Payment payment, ClientProfile client, SpecialistProfile specialist, Session session) {
        return processPayment(payment, client, specialist, session.getStartAt());
    }

    @Override
    public ExternalPaymentResult processPayment(Payment payment, ClientProfile client, SpecialistProfile specialist, java.time.LocalDateTime appointmentStart) {
        long startedAt = System.nanoTime();
        String phase = "request_preparation";
        try {
            var split = buildPaymentSplitRequest(payment, specialist);
            var paymentRequest = buildPaymentRequest(payment, client, split, appointmentStart);
            phase = "http_request";
            log.info("Asaas payment creation started: paymentId={}", payment.getId());
            var paymentResponse = asaasSdk.createPayment(paymentRequest);
            log.info("Asaas payment creation succeeded: paymentId={}, externalPaymentId={}, durationMs={}",
                    payment.getId(), paymentResponse.id(), elapsedMillis(startedAt));
            return new ExternalPaymentResult(paymentResponse.id(), paymentResponse.invoiceUrl());
        }
        catch (Exception e) {
            log.error("Asaas payment creation failed: paymentId={}, phase={}, exceptionType={}, httpStatus={}, durationMs={}",
                    payment.getId(), phase, e.getClass().getSimpleName(), httpStatus(e), elapsedMillis(startedAt));
            throw new RuntimeException("Failed to process payment in Asaas", e);
        }
    }

    @Override
    public Optional<ExternalPaymentResult> findPaymentByExternalReference(String externalReference) {
        long startedAt = System.nanoTime();
        int matchCount = -1;
        try {
            log.info("Asaas payment reconciliation started: externalReference={}", externalReference);
            List<com.soupulsar.infrastructure.gateway.asaas.dto.PaymentDetailResponse> matches =
                    asaasSdk.findPaymentsByExternalReference(externalReference);
            matchCount = matches.size();
            if (matches.size() > 1) {
                throw new IllegalStateException("Multiple Asaas payments found for external reference " + externalReference);
            }
            Optional<ExternalPaymentResult> result = matches.stream()
                    .findFirst()
                    .map(payment -> new ExternalPaymentResult(payment.id(), payment.paymentLink()));
            log.info("Asaas payment reconciliation completed: externalReference={}, matchCount={}, found={}, durationMs={}",
                    externalReference, matchCount, result.isPresent(), elapsedMillis(startedAt));
            return result;
        } catch (Exception e) {
            log.error("Asaas payment reconciliation failed: externalReference={}, matchCount={}, exceptionType={}, httpStatus={}, durationMs={}",
                    externalReference, matchCount, e.getClass().getSimpleName(), httpStatus(e), elapsedMillis(startedAt));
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
        var requestBuilder = PaymentSaveRequestDto.builder()
                .customer(client.getExternalCustomerId())
                .billingType(PaymentSaveRequestBillingType.fromValue(payment.getPaymentMethod().toString()))
                .value(payment.getAmounts().getFinalAmount().toDouble())
                .externalReference(payment.getId().toString())
                .split(List.of(split))
                .dueDate(dueDate.toString());
        if (payment.getBookingAttemptId() != null) {
            requestBuilder.callback(buildPaymentCallbackRequest(payment.getBookingAttemptId()));
        }
        return requestBuilder.build();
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

    private PaymentCallbackRequestDto buildPaymentCallbackRequest(UUID bookingAttemptId) {
        String successUrl = UriComponentsBuilder.fromUriString(frontendBaseUrl)
                .path("/payment/return")
                .queryParam("attemptId", bookingAttemptId)
                .build()
                .encode()
                .toUriString();
        return PaymentCallbackRequestDto.builder()
                .successUrl(successUrl)
                .autoRedirect(true)
                .build();
    }

    private Integer httpStatus(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ApiError apiError) {
                return apiError.getStatus();
            }
        }
        return null;
    }

    private long elapsedMillis(long startedAt) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }
}
