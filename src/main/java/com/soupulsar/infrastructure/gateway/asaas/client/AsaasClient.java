package com.soupulsar.infrastructure.gateway.asaas.client;

import com.asaas.apisdk.models.CustomerSaveRequestDto;
import com.asaas.apisdk.models.PaymentRefundRequestDto;
import com.asaas.apisdk.models.PaymentSaveRequestDto;
import java.util.List;
import com.soupulsar.infrastructure.gateway.asaas.dto.CustomerCreateResponse;
import com.soupulsar.infrastructure.gateway.asaas.dto.PaymentCreateResponse;
import com.soupulsar.infrastructure.gateway.asaas.dto.PaymentDetailResponse;

public interface AsaasClient {

    CustomerCreateResponse createCustomer(CustomerSaveRequestDto request);
    PaymentCreateResponse  createPayment(PaymentSaveRequestDto request);
    List<PaymentDetailResponse> findPaymentsByExternalReference(String externalReference);
    PaymentDetailResponse retrieveSinglePayment(String paymentExternalReference);
    void refundPayment(String paymentExternalReference, PaymentRefundRequestDto refundRequest);
    void cancelPayment(String paymentExternalPaymentId);
}
