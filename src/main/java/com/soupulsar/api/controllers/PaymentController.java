package com.soupulsar.api.controllers;

import com.soupulsar.application.dto.request.AsaasWebhookRequest;
import com.soupulsar.application.dto.request.CreatePaymentRequest;
import com.soupulsar.application.dto.response.PaymentProcessedResponse;
import com.soupulsar.application.usecase.payment.CreatePaymentUseCase;
import com.soupulsar.application.usecase.payment.HandlePaymentWebhookUseCase;
import com.soupulsar.application.usecase.payment.ProcessPaymentUseCase;
import com.soupulsar.domain.model.enums.GatewayPaymentEvent;
import com.soupulsar.infrastructure.gateway.asaas.AsaasEventMapper;
import com.soupulsar.infrastructure.gateway.asaas.AsaasWebhookSignatureValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final AsaasWebhookSignatureValidator signatureValidator;
    private final AsaasEventMapper eventMapper;
    private final HandlePaymentWebhookUseCase  handlePaymentWebhookUseCase;
    private final CreatePaymentUseCase createPaymentUseCase;
    private final ProcessPaymentUseCase processPaymentUseCase;

    @PostMapping
    public ResponseEntity<PaymentProcessedResponse> createPayment(@RequestBody CreatePaymentRequest request) {
        return ResponseEntity.ok(createPaymentUseCase.execute(request));
    }

    @PostMapping("/process/{paymentId}")
    public ResponseEntity<PaymentProcessedResponse> processPayment(@PathVariable UUID paymentId) {

        var response = processPaymentUseCase.execute(paymentId);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/webhook")
    public ResponseEntity<Void> handlePaymentWebhook(@RequestHeader("asaas-access-token") String token, @RequestBody AsaasWebhookRequest request) {

        if (!signatureValidator.isValid(token)){
            return ResponseEntity.status(401).build();
        }

        GatewayPaymentEvent event = eventMapper.map(request.event());

        if (event == GatewayPaymentEvent.IGNORE){
            return ResponseEntity.ok().build();
        }

        handlePaymentWebhookUseCase.execute(request.id(), request.payment().id(), request.payment().externalReference(),
                request.payment().confirmedDate(), hasFinancialEventTimestamp(request) ? request.dateCreated() : null,
                event, request.payment().refunds());

        return ResponseEntity.ok().build();
    }

    private boolean hasFinancialEventTimestamp(AsaasWebhookRequest request) {
        String event = request.event() == null ? "" : request.event().trim();
        if ("PAYMENT_CONFIRMED".equalsIgnoreCase(event)) return true;
        // PAYMENT_RECEIVED is the immediate payment event for Pix, but for cards and
        // bank slips it can mean later credit availability, not when the payer paid.
        return "PAYMENT_RECEIVED".equalsIgnoreCase(event)
                && "PIX".equalsIgnoreCase(request.payment().billingType());
    }
}
