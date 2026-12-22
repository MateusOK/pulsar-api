package com.soupulsar.infrastructure.gateway.asaas.client;

import com.asaas.apisdk.AsaasSdk;
import com.asaas.apisdk.models.CustomerSaveRequestDto;
import com.asaas.apisdk.models.ListPaymentsParameters;
import com.asaas.apisdk.models.PaymentRefundRequestDto;
import com.asaas.apisdk.models.PaymentSaveRequestDto;
import com.soupulsar.infrastructure.gateway.asaas.dto.CustomerCreateResponse;
import com.soupulsar.infrastructure.gateway.asaas.dto.PaymentCreateResponse;
import com.soupulsar.infrastructure.gateway.asaas.dto.PaymentDetailResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class AsaasClientImpl implements AsaasClient {

    private final AsaasSdk asaasSdk;

    @Override
    public CustomerCreateResponse createCustomer(CustomerSaveRequestDto request) {

        var response = asaasSdk.customer.createNewCustomer(request);

        return new CustomerCreateResponse(response.getId());
    }

    @Override
    public PaymentCreateResponse createPayment(PaymentSaveRequestDto request) {

        var response = asaasSdk.payment.createNewPayment(request);

        return new PaymentCreateResponse(response.getId(),  response.getInvoiceUrl());
    }

    @Override
    public List<PaymentDetailResponse> findPaymentsByExternalReference(String externalReference) {
        var response = asaasSdk.payment.listPayments(
                ListPaymentsParameters.builder()
                        .externalReference(externalReference)
                        .limit(2L)
                        .build()
        );

        return response.getData() == null
                ? List.of()
                : response.getData().stream()
                        .map(payment -> new PaymentDetailResponse(
                                payment.getId(),
                                payment.getInvoiceUrl() != null ? payment.getInvoiceUrl() : payment.getPaymentLink(),
                                payment.getStatus() == null ? null : payment.getStatus().getValue(), false, false
                        ))
                        .toList();
    }

    @Override
    public PaymentDetailResponse retrieveSinglePayment(String paymentExternalReference) {

        var response = asaasSdk.payment.retrieveASinglePayment(paymentExternalReference);
        boolean refunded = response.getRefunds() != null && response.getRefunds().stream()
                .anyMatch(refund -> refund.getStatus() != null && "DONE".equalsIgnoreCase(refund.getStatus().getValue()));
        boolean hasRefundOperation = response.getRefunds() != null && !response.getRefunds().isEmpty();
        return new PaymentDetailResponse(response.getId(), response.getPaymentLink(),
                response.getStatus() == null ? null : response.getStatus().getValue(), refunded, hasRefundOperation);
    }
    @Override
    public void refundPayment(String paymentExternalReference, PaymentRefundRequestDto refundRequest) {
        asaasSdk.payment.refundPayment(paymentExternalReference, refundRequest);
    }

    @Override
    public void cancelPayment(String paymentExternalPaymentId) {
        asaasSdk.payment.deletePayment(paymentExternalPaymentId);
    }
}
