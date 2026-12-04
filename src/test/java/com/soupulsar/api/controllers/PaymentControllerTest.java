package com.soupulsar.api.controllers;

import com.soupulsar.application.dto.request.CreatePaymentRequest;
import com.soupulsar.application.dto.response.PaymentProcessedResponse;
import com.soupulsar.application.usecase.payment.CreatePaymentUseCase;
import com.soupulsar.application.usecase.payment.HandlePaymentWebhookUseCase;
import com.soupulsar.application.usecase.payment.ProcessPaymentUseCase;
import com.soupulsar.domain.model.enums.PaymentMethod;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private CreatePaymentUseCase createPaymentUseCase;

    private PaymentController controller;

    @BeforeEach
    void setUp() {
        controller = new PaymentController(
                mock(AsaasWebhookSignatureValidator.class),
                mock(AsaasEventMapper.class),
                mock(HandlePaymentWebhookUseCase.class),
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
}
