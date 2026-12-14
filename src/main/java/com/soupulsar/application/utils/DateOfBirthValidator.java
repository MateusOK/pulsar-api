package com.soupulsar.application.utils;

import java.time.LocalDate;

public final class DateOfBirthValidator {

    private DateOfBirthValidator() {
    }

    public static void validateAdult(LocalDate dateOfBirth) {
        if (dateOfBirth != null && dateOfBirth.isAfter(LocalDate.now().minusYears(18))) {
            throw new IllegalArgumentException("User must be at least 18 years old");
        }
    }
}
