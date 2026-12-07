package com.soupulsar.application.dto.response;

import com.soupulsar.domain.model.enums.SpecialistType;
import com.soupulsar.domain.model.vo.Money;
import com.soupulsar.domain.model.vo.Presentation;
import com.soupulsar.domain.model.vo.RegistrationNumber;

import java.math.BigDecimal;
import java.util.UUID;

public record GetAllSpecialistsResponse(
        UUID id,
        String name,
        String city,
        String state,
        RegistrationNumber registrationNumber,
        Presentation presentation,
        Money price,
        Long sessionsCompleted
        , SpecialistType specialistType,
        BigDecimal averageRating
) {
}
