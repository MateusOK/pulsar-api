package com.soupulsar.application.dto.request;

import com.soupulsar.domain.model.enums.SpecialistType;
import com.soupulsar.domain.model.vo.Address;
import com.soupulsar.domain.model.vo.EmergencyContact;
import com.soupulsar.domain.model.vo.Money;
import jakarta.validation.constraints.Email;

import java.time.LocalDate;
import java.util.List;

public record UpdateUserProfileRequest(

        String name,
        String phone,
        Address address,
        EmergencyContact emergencyContact,
        @Email
        String email,
        String about,
        String personalDescription,
        String presentationVideoUrl,
        String base64Image,
        List<String> education,
        List<String> clinicalSpecialties,
        List<String> therapeuticApproaches,
        SpecialistType specialistType,
        Money sessionPrice,
        LocalDate dateOfBirth
) {
}
