package com.soupulsar.domain.model.session;

import com.soupulsar.domain.exceptions.InvalidSessionStateException;
import com.soupulsar.domain.model.enums.SessionStatus;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.UUID;

 /**
  * Represents a session between a specialist and a client.
  */

@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Getter
@Builder
public class Session {

    private final UUID sessionId;
    private final UUID specialistId;
    private final UUID clientId;

    private LocalDateTime startAt;
    private LocalDateTime endAt;

    private SessionStatus status;


    public static Session scheduleSession(UUID specialistId, UUID clientId, LocalDateTime startAt, LocalDateTime endAt) {
        return new SessionBuilder()
                .sessionId(UUID.randomUUID())
                .specialistId(specialistId)
                .clientId(clientId)
                .startAt(startAt)
                .endAt(endAt)
                .status(SessionStatus.AWAITING_PAYMENT)
                .build();
    }

    public static Session confirmed(UUID specialistId, UUID clientId, LocalDateTime startAt, LocalDateTime endAt) {
        if (specialistId == null || clientId == null || startAt == null || endAt == null || !endAt.isAfter(startAt)) {
            throw new IllegalArgumentException("Invalid confirmed session data");
        }
        return new Session(UUID.randomUUID(), specialistId, clientId, startAt, endAt, SessionStatus.CONFIRMED);
    }

    public static Session restore(UUID sessionId, UUID specialistId, UUID clientId, LocalDateTime startAt, LocalDateTime endAt, SessionStatus status) {
        return new Session(sessionId, specialistId, clientId, startAt, endAt, status);
    }

    public void confirmPayment() {
        if (this.status != SessionStatus.AWAITING_PAYMENT) {
            throw new InvalidSessionStateException("Payment can only be confirmed for sessions awaiting payment.");
        }
        this.status = SessionStatus.CONFIRMED;
    }

    public void cancelSession() {
        if (this.status == SessionStatus.CANCELLED
                || this.status == SessionStatus.COMPLETED
                || this.status == SessionStatus.NO_SHOW
                || this.status == SessionStatus.PENDING_COMPLETION) {
            throw new InvalidSessionStateException("Session cannot be cancelled from status: " + this.status);
        }
        this.status = SessionStatus.CANCELLED;
    }

    public void rescheduleSession(LocalDateTime newStartAt, LocalDateTime newEndAt) {
        if (status != SessionStatus.CONFIRMED) {
            throw new InvalidSessionStateException("Session cannot be rescheduled from status: " + this.status);
        }

        if (!newEndAt.isAfter(newStartAt)) {
            throw new IllegalArgumentException("End time must be after start time.");
        }
        this.startAt = newStartAt;
        this.endAt = newEndAt;
    }

    public void markAsPendingCompletion() {
        if (this.status != SessionStatus.CONFIRMED) {
            throw new InvalidSessionStateException("Only confirmed sessions can transition to pending completion.");
        }
        this.status = SessionStatus.PENDING_COMPLETION;
    }

    public void completeSession() {
        if (this.status != SessionStatus.PENDING_COMPLETION) {
            throw new InvalidSessionStateException("Only sessions pending completion can be completed.");
        }
        this.status = SessionStatus.COMPLETED;
    }

    public void cancelPendingCompletion() {
        if (this.status != SessionStatus.PENDING_COMPLETION) {
            throw new InvalidSessionStateException("Only sessions pending completion can be cancelled via completion.");
        }
        this.status = SessionStatus.CANCELLED;
    }

    public void markAsNoShow() {
        if (this.status != SessionStatus.PENDING_COMPLETION) {
            throw new InvalidSessionStateException("Only sessions pending completion can be marked as no show.");
        }
        this.status = SessionStatus.NO_SHOW;
    }

    public boolean overlaps(LocalDateTime startAt, LocalDateTime endAt) {
        return this.startAt.isBefore(endAt) && startAt.isBefore(this.endAt);
    }

    public boolean isAwaitingPayment(){
        return this.status == SessionStatus.AWAITING_PAYMENT;
    }

    public boolean isConfirmed() {
        return this.status == SessionStatus.CONFIRMED;
    }

    public boolean isPendingCompletion() {
        return this.status == SessionStatus.PENDING_COMPLETION;
    }

    public boolean isCompleted(){
        return this.status == SessionStatus.COMPLETED;
    }

    public boolean isCancelled(){
        return this.status == SessionStatus.CANCELLED;
    }

    public boolean isNoShow() {
        return this.status == SessionStatus.NO_SHOW;
    }

    public boolean belongsTo(UUID clientId, UUID specialistId) {
        return this.clientId.equals(clientId) && this.specialistId.equals(specialistId);
    }
}
