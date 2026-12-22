package com.soupulsar.application.booking;

public class BookingAttemptNotConfirmableException extends IllegalStateException {
    public BookingAttemptNotConfirmableException(String message) {
        super(message);
    }
}
