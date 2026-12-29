package com.soupulsar.infrastructure.gateway.asaas;

import com.asaas.apisdk.models.PaymentSaveRequestBillingType;
import com.asaas.apisdk.models.PaymentSaveRequestDto;
import com.soupulsar.application.dto.response.ExternalPaymentResult;
import com.soupulsar.domain.model.enums.PaymentMethod;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.vo.Money;
import com.soupulsar.domain.model.vo.PaymentAmounts;
import com.soupulsar.domain.model.vo.PaymentSplit;
import com.soupulsar.infrastructure.gateway.asaas.client.AsaasClient;
import com.soupulsar.infrastructure.gateway.asaas.dto.PaymentCreateResponse;
import com.soupulsar.infrastructure.gateway.asaas.dto.PaymentDetailResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.soupulsar.test.factory.TestDomainFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class AsaasPaymentGatewayTest {

    @Mock
    AsaasClient asaasClient;

    private AsaasPaymentGateway gateway;

    @BeforeEach
    void setUp() {
        gateway = new AsaasPaymentGateway(asaasClient, Clock.systemDefaultZone(), "https://stg.soupulsar.com/");
    }

    @Test
    void processPayment_calls_sdk_and_returns_external_result() {
        var sessionId = UUID.randomUUID();
        var specialistId = UUID.randomUUID();
        var clientId = UUID.randomUUID();

        var payment = TestDomainFactory.simplePayment(sessionId, specialistId, clientId);
        var specialist = TestDomainFactory.specialist(specialistId, "wallet-1");
        var client = TestDomainFactory.clientWithExternal(clientId, "cust-1");
        var session = TestDomainFactory.futureSession(specialistId, clientId);

        when(asaasClient.createPayment(any())).thenReturn(new PaymentCreateResponse("pay-123", "http://invoice"));

        ExternalPaymentResult result = gateway.processPayment(payment, client, specialist, session);

        assertEquals("pay-123", result.externalReference());
        assertEquals("http://invoice", result.paymentUrl());
        ArgumentCaptor<com.asaas.apisdk.models.PaymentSaveRequestDto> request = ArgumentCaptor.forClass(com.asaas.apisdk.models.PaymentSaveRequestDto.class);
        verify(asaasClient).createPayment(request.capture());
        assertEquals(payment.getAmounts().getFinalAmount().toDouble(), request.getValue().getValue());
        assertNull(request.getValue().getCallback());
    }

    @Test
    void processPayment_includes_booking_attempt_return_callback_and_preserves_request_fields() {
        var fixedClock = Clock.fixed(Instant.parse("2030-01-01T10:00:00Z"), ZoneOffset.UTC);
        var gatewayWithFixedClock = new AsaasPaymentGateway(asaasClient, fixedClock, "https://soupulsar.com");
        var attemptId = UUID.randomUUID();
        var specialistId = UUID.randomUUID();
        var clientId = UUID.randomUUID();
        var payment = Payment.createForBookingAttempt(attemptId, specialistId, clientId,
                new PaymentAmounts(new Money(new BigDecimal("100.00")), new Money(new BigDecimal("0.00"))),
                new PaymentSplit(new Money(new BigDecimal("30.00")), new Money(new BigDecimal("70.00"))),
                PaymentMethod.CREDIT_CARD);
        var specialist = TestDomainFactory.specialist(specialistId, "wallet-1");
        var client = TestDomainFactory.clientWithExternal(clientId, "cust-1");
        when(asaasClient.createPayment(any())).thenReturn(new PaymentCreateResponse("pay-123", "http://invoice"));

        gatewayWithFixedClock.processPayment(payment, client, specialist, LocalDateTime.of(2030, 1, 5, 10, 0));

        ArgumentCaptor<PaymentSaveRequestDto> request = ArgumentCaptor.forClass(PaymentSaveRequestDto.class);
        verify(asaasClient).createPayment(request.capture());
        var dto = request.getValue();
        assertEquals("cust-1", dto.getCustomer());
        assertEquals(PaymentSaveRequestBillingType.CREDIT_CARD, dto.getBillingType());
        assertEquals(100.00, dto.getValue());
        assertEquals(payment.getId().toString(), dto.getExternalReference());
        assertEquals("2030-01-04", dto.getDueDate());
        assertNotNull(dto.getSplit());
        assertEquals(1, dto.getSplit().size());
        assertEquals("wallet-1", dto.getSplit().getFirst().getWalletId());
        assertEquals(70.00, dto.getSplit().getFirst().getFixedValue());

        var callback = dto.getCallback();
        assertNotNull(callback);
        assertEquals("https://soupulsar.com/payment/return?attemptId=" + attemptId, callback.getSuccessUrl());
        assertTrue(callback.getAutoRedirect());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://stg.soupulsar.com",
            "https://stg.soupulsar.com/",
            "https://stg.soupulsar.com///"
    })
    void processPayment_normalizes_trailing_slashes_on_frontend_url(String configuredUrl) {
        var customGateway = new AsaasPaymentGateway(asaasClient, Clock.systemDefaultZone(), configuredUrl);
        var attemptId = UUID.randomUUID();
        var specialistId = UUID.randomUUID();
        var clientId = UUID.randomUUID();
        var payment = Payment.createForBookingAttempt(attemptId, specialistId, clientId,
                new PaymentAmounts(new Money(new BigDecimal("100.00")), new Money(new BigDecimal("0.00"))),
                new PaymentSplit(new Money(new BigDecimal("30.00")), new Money(new BigDecimal("70.00"))),
                PaymentMethod.PIX);
        var specialist = TestDomainFactory.specialist(specialistId, "wallet-1");
        var client = TestDomainFactory.clientWithExternal(clientId, "cust-1");
        when(asaasClient.createPayment(any())).thenReturn(new PaymentCreateResponse("pay-123", "http://invoice"));

        customGateway.processPayment(payment, client, specialist, LocalDateTime.of(2030, 1, 3, 10, 0));

        ArgumentCaptor<PaymentSaveRequestDto> request = ArgumentCaptor.forClass(PaymentSaveRequestDto.class);
        verify(asaasClient).createPayment(request.capture());
        var callback = request.getValue().getCallback();
        assertNotNull(callback);
        assertEquals("https://stg.soupulsar.com/payment/return?attemptId=" + attemptId, callback.getSuccessUrl());
        assertTrue(callback.getAutoRedirect());
    }

    @Test
    void constructor_rejects_null_or_blank_frontend_url() {
        assertThrows(IllegalArgumentException.class,
                () -> new AsaasPaymentGateway(asaasClient, Clock.systemDefaultZone(), null));
        assertThrows(IllegalArgumentException.class,
                () -> new AsaasPaymentGateway(asaasClient, Clock.systemDefaultZone(), "   "));
        assertThrows(IllegalArgumentException.class,
                () -> new AsaasPaymentGateway(asaasClient, Clock.systemDefaultZone(), "/"));
    }

    @Test
    void springContext_loads_app_frontend_url_from_frontend_url_property() {
        var attemptId = UUID.randomUUID();
        var specialistId = UUID.randomUUID();
        var clientId = UUID.randomUUID();
        var payment = Payment.createForBookingAttempt(attemptId, specialistId, clientId,
                new PaymentAmounts(new Money(new BigDecimal("100.00")), new Money(new BigDecimal("0.00"))),
                new PaymentSplit(new Money(new BigDecimal("30.00")), new Money(new BigDecimal("70.00"))),
                PaymentMethod.PIX);
        var specialist = TestDomainFactory.specialist(specialistId, "wallet-1");
        var client = TestDomainFactory.clientWithExternal(clientId, "cust-1");
        when(asaasClient.createPayment(any())).thenReturn(new PaymentCreateResponse("pay-123", "http://invoice"));

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("FRONTEND_URL=https://soupulsar.com/")
                .withBean(AsaasClient.class, () -> asaasClient)
                .withBean(Clock.class, Clock::systemDefaultZone)
                .withBean(AsaasPaymentGateway.class)
                .run(context -> {
                    assertNull(context.getStartupFailure());
                    var configuredGateway = context.getBean(AsaasPaymentGateway.class);
                    configuredGateway.processPayment(payment, client, specialist, LocalDateTime.of(2030, 1, 3, 10, 0));

                    ArgumentCaptor<PaymentSaveRequestDto> request = ArgumentCaptor.forClass(PaymentSaveRequestDto.class);
                    verify(asaasClient).createPayment(request.capture());
                    var callback = request.getValue().getCallback();
                    assertNotNull(callback);
                    assertEquals("https://soupulsar.com/payment/return?attemptId=" + attemptId, callback.getSuccessUrl());
                    assertTrue(callback.getAutoRedirect());
                });
    }

    @Test
    void springContext_fails_when_frontend_url_property_is_missing_or_blank() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("FRONTEND_URL=")
                .withBean(AsaasClient.class, () -> asaasClient)
                .withBean(Clock.class, Clock::systemDefaultZone)
                .withBean(AsaasPaymentGateway.class)
                .run(context -> assertNotNull(context.getStartupFailure()));

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
                .withBean(AsaasClient.class, () -> asaasClient)
                .withBean(Clock.class, Clock::systemDefaultZone)
                .withBean(AsaasPaymentGateway.class)
                .run(context -> assertNotNull(context.getStartupFailure()));
    }

    @Test
    void retrieveSinglePaymentLink_returns_payment_link_from_sdk() {
        when(asaasClient.retrieveSinglePayment("ref-1")).thenReturn(new PaymentDetailResponse("pay-1", "link-1"));

        String link = gateway.retrieveSinglePaymentLink("ref-1");

        assertEquals("link-1", link);
        verify(asaasClient, times(1)).retrieveSinglePayment("ref-1");
    }

    @Test
    void retrieveSinglePaymentLink_wraps_sdk_exception() {
        when(asaasClient.retrieveSinglePayment("ref-2")).thenThrow(new RuntimeException("sdk fail"));
        RuntimeException ex = assertThrows(RuntimeException.class, () -> gateway.retrieveSinglePaymentLink("ref-2"));
        assertEquals("sdk fail", ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage());
    }

    @Test
    void paymentCreationFailureLogsSafeDiagnosticFields(CapturedOutput output) {
        var sessionId = UUID.randomUUID();
        var specialistId = UUID.randomUUID();
        var clientId = UUID.randomUUID();
        var payment = TestDomainFactory.simplePayment(sessionId, specialistId, clientId);
        var specialist = TestDomainFactory.specialist(specialistId, "wallet-1");
        var client = TestDomainFactory.clientWithExternal(clientId, "cust-1");
        var session = TestDomainFactory.futureSession(specialistId, clientId);
        when(asaasClient.createPayment(any())).thenThrow(new IllegalArgumentException("sensitive-response-content"));

        assertThrows(RuntimeException.class, () -> gateway.processPayment(payment, client, specialist, session));

        assertTrue(output.toString().contains("paymentId=" + payment.getId()));
        assertTrue(output.toString().contains("exceptionType=IllegalArgumentException"));
        assertTrue(output.toString().contains("phase=http_request"));
        assertFalse(output.toString().contains("sensitive-response-content"));
    }
}
