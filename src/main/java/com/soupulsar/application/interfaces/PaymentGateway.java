package com.soupulsar.application.interfaces;

import com.soupulsar.application.dto.response.ExternalPaymentResult;
import com.soupulsar.domain.model.client.ClientProfile;
import com.soupulsar.domain.model.payment.Payment;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.model.specialist.SpecialistProfile;

import java.util.Optional;
import java.time.LocalDateTime;

public interface PaymentGateway {
    ExternalPaymentResult processPayment(Payment payment, ClientProfile customer, SpecialistProfile specialist, Session session);
    ExternalPaymentResult processPayment(Payment payment, ClientProfile customer, SpecialistProfile specialist, LocalDateTime appointmentStart);
    Optional<ExternalPaymentResult> findPaymentByExternalReference(String externalReference);
    String retrieveSinglePaymentLink(String paymentExternalReference);
    void refundPayment(String paymentExternalReference, Double amount);
    void cancelPayment(String paymentExternalPaymentId);
    String retrievePaymentStatus(String paymentExternalPaymentId);
    boolean isPaymentRefunded(String paymentExternalPaymentId);
    boolean hasRefundOperation(String paymentExternalPaymentId);
}
