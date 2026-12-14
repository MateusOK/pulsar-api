package com.soupulsar.application.dto.response;

import com.soupulsar.domain.model.enums.SpecialistType;
import com.soupulsar.domain.model.vo.Money;
import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

@Builder
public record SpecialistProfileResponse(
        String name,
        String email,
        String telephone,
        LocalDate birthday,
        SpecialistType specialistType,
        Money sessionPrice,
        List<String> therapeuticApproaches,
        List<String> clinicalSpecialties,
        List<String> education,
        AddressResponse addressResponse
) implements UserProfileResponse {
}
