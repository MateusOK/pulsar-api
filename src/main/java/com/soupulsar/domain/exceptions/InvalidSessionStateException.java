package com.soupulsar.domain.exceptions;

public class InvalidSessionStateException extends BusinessRuleException {
    public InvalidSessionStateException(String message) {
        super(message);
    }
}
