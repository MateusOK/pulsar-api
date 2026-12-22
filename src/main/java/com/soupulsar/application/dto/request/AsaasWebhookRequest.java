package com.soupulsar.application.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AsaasWebhookRequest(String id, String event, String dateCreated, Payment payment) {

    public AsaasWebhookRequest(String id, String event, Payment payment) {
        this(id, event, null, payment);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Payment(String id, String externalReference, String confirmedDate, String paymentDate,
                          String billingType, List<Refund> refunds) {
        public Payment(String id, String externalReference, String confirmedDate, String paymentDate, List<Refund> refunds) {
            this(id, externalReference, confirmedDate, paymentDate, null, refunds);
        }
        public Payment(String id, String externalReference, List<Refund> refunds) {
            this(id, externalReference, null, null, null, refunds);
        }
    }
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Refund(String status) {
    }
}
