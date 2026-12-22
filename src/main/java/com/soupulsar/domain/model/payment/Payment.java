package com.soupulsar.domain.model.payment;

import com.soupulsar.domain.model.enums.PaymentMethod;
import com.soupulsar.domain.model.enums.PaymentStatus;
import com.soupulsar.domain.model.vo.PaymentAmounts;
import com.soupulsar.domain.model.vo.PaymentSplit;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder(access = AccessLevel.PRIVATE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class Payment {

    private UUID id;
    private UUID sessionId;
    private UUID bookingAttemptId;
    private UUID specialistId;
    private UUID clientId;
    private String externalPaymentId;
    private String paymentLink;

    private PaymentAmounts amounts;
    private PaymentSplit split;

    private PaymentMethod paymentMethod;
    private PaymentStatus paymentStatus;

    private Instant paidAt;
    private Instant refundedAt;
    private Instant externalCreationMayHaveStartedAt;

    public static Payment create(UUID sessionId, UUID specialistId, UUID clientId, PaymentAmounts amounts, PaymentSplit split, PaymentMethod paymentMethod) {
        validateSplitParams(split, amounts);
        validateCreationParams(sessionId, specialistId, clientId, paymentMethod);
        return Payment.builder()
                .id(UUID.randomUUID())
                .sessionId(sessionId)
                .specialistId(specialistId)
                .clientId(clientId)
                .paymentMethod(paymentMethod)
                .amounts(amounts)
                .split(split)
                .paymentStatus(PaymentStatus.CREATED)
                .build();
    }

    public static Payment createForBookingAttempt(UUID bookingAttemptId, UUID specialistId, UUID clientId,
                                                  PaymentAmounts amounts, PaymentSplit split, PaymentMethod paymentMethod) {
        validateSplitParams(split, amounts);
        if (bookingAttemptId == null || specialistId == null || clientId == null || paymentMethod == null) {
            throw new IllegalArgumentException("Payment booking parameters cannot be null");
        }
        return Payment.builder().id(UUID.randomUUID()).bookingAttemptId(bookingAttemptId)
                .specialistId(specialistId).clientId(clientId).paymentMethod(paymentMethod)
                .amounts(amounts).split(split).paymentStatus(PaymentStatus.CREATED).build();
    }

    public static Payment restore(UUID id, UUID sessionId, UUID specialistId, UUID clientId, String externalPaymentId, String paymentLink, PaymentAmounts amounts, PaymentSplit split, PaymentMethod paymentMethod, PaymentStatus paymentStatus, Instant paidAt, Instant refundedAt) {
        return Payment.builder()
                .id(id)
                .sessionId(sessionId)
                .specialistId(specialistId)
                .clientId(clientId)
                .externalPaymentId(externalPaymentId)
                .paymentLink(paymentLink)
                .amounts(amounts)
                .split(split)
                .paymentMethod(paymentMethod)
                .paymentStatus(paymentStatus)
                .paidAt(paidAt)
                .refundedAt(refundedAt)
                .build();
    }

    public static Payment restore(UUID id, UUID sessionId, UUID bookingAttemptId, UUID specialistId, UUID clientId,
                                  String externalPaymentId, String paymentLink, PaymentAmounts amounts, PaymentSplit split,
                                  PaymentMethod paymentMethod, PaymentStatus paymentStatus, Instant paidAt, Instant refundedAt) {
        Payment payment = restore(id, sessionId, specialistId, clientId, externalPaymentId, paymentLink, amounts,
                split, paymentMethod, paymentStatus, paidAt, refundedAt);
        payment.bookingAttemptId = bookingAttemptId;
        return payment;
    }

    public static Payment restore(UUID id, UUID sessionId, UUID bookingAttemptId, UUID specialistId, UUID clientId,
                                  String externalPaymentId, String paymentLink, PaymentAmounts amounts, PaymentSplit split,
                                  PaymentMethod paymentMethod, PaymentStatus paymentStatus, Instant paidAt, Instant refundedAt,
                                  Instant externalCreationMayHaveStartedAt) {
        Payment payment = restore(id, sessionId, bookingAttemptId, specialistId, clientId, externalPaymentId,
                paymentLink, amounts, split, paymentMethod, paymentStatus, paidAt, refundedAt);
        payment.externalCreationMayHaveStartedAt = externalCreationMayHaveStartedAt;
        return payment;
    }

    public void markAsPending(String externalPaymentId, String paymentLink){
        if (paymentStatus != PaymentStatus.CREATED){
            throw new IllegalStateException("Only CREATED payments can be marked as PENDING");
        }
        if (externalPaymentId == null || externalPaymentId.isBlank()){
            throw new IllegalArgumentException("External reference cannot be null or blank when marking payment as PENDING");
        }
        if (paymentLink == null || paymentLink.isBlank()){
            throw new IllegalArgumentException("Payment link cannot be null or blank when marking payment as PENDING");
        }
        this.externalPaymentId = externalPaymentId;
        this.paymentLink = paymentLink;
        this.paymentStatus = PaymentStatus.PENDING;
    }

    public void markAsPaid(){
        markAsPaidAt(Instant.now());
    }

    public void markAsPaidAt(Instant confirmedAt) {
        if (paymentStatus != PaymentStatus.CREATED && paymentStatus != PaymentStatus.PENDING && paymentStatus != PaymentStatus.OVERDUE && paymentStatus != PaymentStatus.CANCELLED){
            throw new IllegalStateException("Payment cannot be marked as PAID from " + paymentStatus);
        } else {
            this.paymentStatus = PaymentStatus.PAID;
            this.paidAt = confirmedAt;
        }
    }

    public void markRefundPendingForLatePayment(Instant paidAt) {
        if (paymentStatus == PaymentStatus.CANCELLED || paymentStatus == PaymentStatus.FAILED) {
            paymentStatus = PaymentStatus.PAID;
            this.paidAt = paidAt;
        }
        if (paymentStatus == PaymentStatus.PAID) requestRefund();
        else if (paymentStatus != PaymentStatus.REFUND_PENDING) throw new IllegalStateException("Payment is not eligible for refund");
    }

    public void markAsFailed(){
        if (paymentStatus != PaymentStatus.CREATED && paymentStatus != PaymentStatus.PENDING && paymentStatus != PaymentStatus.OVERDUE){
            throw new IllegalStateException("Payment cannot be marked as FAILED from status: " + paymentStatus);
        }
        this.paymentStatus = PaymentStatus.FAILED;
    }

    public void markAsOverdue(){
        if (paymentStatus != PaymentStatus.PENDING){
            throw new IllegalStateException("Only PENDING payments can be marked as OVERDUE");
        }
        this.paymentStatus = PaymentStatus.OVERDUE;
    }

    public void changePaymentMethod(PaymentMethod newMethod){
        if (paymentStatus != PaymentStatus.CREATED && paymentStatus != PaymentStatus.PENDING){
            throw new IllegalStateException("Payment method can only be changed before payment is completed");
        }
        if (newMethod == null){
            throw new IllegalArgumentException("New payment method cannot be null");
        }
        this.paymentMethod = newMethod;
    }

    public void markAsRefunded(){
        if (paymentStatus != PaymentStatus.REFUND_PENDING){
            throw new IllegalStateException("Only pending refunds can be marked as refunded");
        }
        this.paymentStatus = PaymentStatus.REFUNDED;
        this.refundedAt = Instant.now();
    }

    public void requestRefund(){
        if (paymentStatus != PaymentStatus.PAID){
            throw new IllegalStateException("Only PAID payments can be requested for REFUND");
        }
        this.paymentStatus = PaymentStatus.REFUND_PENDING;
    }

    public void markCancelled() {
        if (paymentStatus != PaymentStatus.CREATED && paymentStatus != PaymentStatus.PENDING
                && paymentStatus != PaymentStatus.OVERDUE) {
            throw new IllegalStateException("Only unpaid payments can be cancelled");
        }
        paymentStatus = PaymentStatus.CANCELLED;
    }

    public void attachExternalReference(String externalPaymentId, String paymentLink) {
        if (externalPaymentId == null || externalPaymentId.isBlank()) throw new IllegalArgumentException("External payment ID is required");
        if (this.externalPaymentId != null && !this.externalPaymentId.equals(externalPaymentId)) {
            throw new IllegalStateException("Payment already has a different external ID");
        }
        this.externalPaymentId = externalPaymentId;
        if (paymentLink != null && !paymentLink.isBlank()) this.paymentLink = paymentLink;
    }

    public void confirmBookingSession(UUID sessionId, String externalPaymentId, Instant confirmedAt) {
        if (this.bookingAttemptId == null || sessionId == null) {
            throw new IllegalStateException("Payment is not associated with a booking attempt");
        }
        if (this.paymentStatus != PaymentStatus.PAID) markAsPaidAt(confirmedAt);
        this.sessionId = sessionId;
        this.bookingAttemptId = null;
        if (this.externalPaymentId == null) this.externalPaymentId = externalPaymentId;
    }

    private static void validateCreationParams(UUID sessionId, UUID specialistId, UUID clientId, PaymentMethod paymentMethod) {
        if (sessionId == null) {
            throw new IllegalArgumentException("Session ID cannot be null");
        }
        if (specialistId == null) {
            throw new IllegalArgumentException("Specialist ID cannot be null");
        }
        if (clientId == null) {
            throw new IllegalArgumentException("Client ID cannot be null");
        }
        if (paymentMethod == null) {
            throw new IllegalArgumentException("Payment method cannot be null");
        }
    }

    private static void validateSplitParams(PaymentSplit split, PaymentAmounts amounts) {
        if (!split.totalAmount().equals(amounts.getFinalAmount())){
            throw new IllegalArgumentException("Payment split total must equal the final payment amount");
        }
    }

    public boolean isPending() {
        return this.paymentStatus == PaymentStatus.PENDING;
    }

    public boolean isCreated() {
        return this.paymentStatus == PaymentStatus.CREATED;
    }

    public boolean isPaid() {
        return this.paymentStatus == PaymentStatus.PAID;
    }

    public boolean hasExternalPaymentId() {
        return this.externalPaymentId != null && !this.externalPaymentId.isBlank();
    }
}
