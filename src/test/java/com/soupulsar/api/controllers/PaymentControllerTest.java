package com.soupulsar.api.controllers;

import com.soupulsar.application.dto.request.CreatePaymentRequest;
import com.soupulsar.application.dto.request.AsaasWebhookRequest;
import com.soupulsar.application.dto.response.PaymentProcessedResponse;
import com.soupulsar.application.usecase.payment.CreatePaymentUseCase;
import com.soupulsar.application.usecase.payment.HandlePaymentWebhookUseCase;
import com.soupulsar.application.usecase.payment.ProcessPaymentUseCase;
import com.soupulsar.domain.model.enums.PaymentMethod;
import com.soupulsar.domain.model.enums.GatewayPaymentEvent;
import com.soupulsar.infrastructure.gateway.asaas.AsaasEventMapper;
import com.soupulsar.infrastructure.gateway.asaas.AsaasWebhookSignatureValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private CreatePaymentUseCase createPaymentUseCase;

    private PaymentController controller;
    private AsaasWebhookSignatureValidator signatureValidator;
    private AsaasEventMapper eventMapper;
    private HandlePaymentWebhookUseCase webhookUseCase;

    @BeforeEach
    void setUp() {
        signatureValidator = mock(AsaasWebhookSignatureValidator.class);
        eventMapper = mock(AsaasEventMapper.class);
        webhookUseCase = mock(HandlePaymentWebhookUseCase.class);
        controller = new PaymentController(
                signatureValidator,
                eventMapper,
                webhookUseCase,
                createPaymentUseCase,
                mock(ProcessPaymentUseCase.class)
        );
    }

    @Test
    void createPaymentReturnsPaymentIdAndAsaasUrl() {
        CreatePaymentRequest request = new CreatePaymentRequest(
                UUID.randomUUID(),
                UUID.randomUUID(),
                PaymentMethod.CREDIT_CARD
        );
        PaymentProcessedResponse expectedResponse = new PaymentProcessedResponse(
                UUID.randomUUID(),
                "https://asaas.example/payment/123"
        );
        when(createPaymentUseCase.execute(request)).thenReturn(expectedResponse);

        ResponseEntity<PaymentProcessedResponse> response = controller.createPayment(request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(expectedResponse, response.getBody());
    }

    @Test
    void passesEventTimestampForDelayedPixReceiptButNotForLaterCardCredit() {
        when(signatureValidator.isValid("valid-token")).thenReturn(true);
        when(eventMapper.map("PAYMENT_RECEIVED")).thenReturn(GatewayPaymentEvent.PAID);
        String financialDate = "2026-12-22";
        String eventDateTime = "2026-12-22 14:14:00";
        var pix = new AsaasWebhookRequest("evt-pix", "PAYMENT_RECEIVED", eventDateTime,
                new AsaasWebhookRequest.Payment("pay-pix", UUID.randomUUID().toString(), financialDate,
                        financialDate, "PIX", null));
        var card = new AsaasWebhookRequest("evt-card", "PAYMENT_RECEIVED", eventDateTime,
                new AsaasWebhookRequest.Payment("pay-card", UUID.randomUUID().toString(), financialDate,
                        financialDate, "CREDIT_CARD", null));

        controller.handlePaymentWebhook("valid-token", pix);
        controller.handlePaymentWebhook("valid-token", card);

        verify(webhookUseCase).execute("evt-pix", "pay-pix", pix.payment().externalReference(),
                financialDate, eventDateTime, GatewayPaymentEvent.PAID, null);
        verify(webhookUseCase).execute("evt-card", "pay-card", card.payment().externalReference(),
                financialDate, null, GatewayPaymentEvent.PAID, null);
    }
}
