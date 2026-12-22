package com.soupulsar.infrastructure.gateway.asaas.dto;

public record PaymentDetailResponse(
        String id,
        String paymentLink,
        String status,
        boolean refunded,
        boolean hasRefundOperation
) {
    public PaymentDetailResponse(String id, String paymentLink) { this(id, paymentLink, null, false, false); }
    public PaymentDetailResponse(String id, String paymentLink, String status) { this(id, paymentLink, status, false, false); }
}
