package com.soupulsar.domain.model.specialist;

import com.soupulsar.domain.model.enums.SpecialistType;
import com.soupulsar.domain.model.vo.Money;
import com.soupulsar.domain.model.vo.Presentation;
import com.soupulsar.domain.model.vo.RegistrationNumber;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.UUID;


@Getter
@Builder
@AllArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public class SpecialistProfile {

    private final UUID userId;
    private LocalDate dateOfBirth;
    private final RegistrationNumber registrationNumber;
    private SpecialistType specialistType;
    private Money sessionPrice;
    private Presentation presentation;
    private String externalPayoutAccountId;


    public static SpecialistProfile create(UUID userId, RegistrationNumber registrationNumber, Presentation presentation,
                                           SpecialistType specialistType, Money sessionPrice, String externalPayoutAccountId) {
        return create(userId, null, registrationNumber, presentation, specialistType, sessionPrice, externalPayoutAccountId);
    }

    public static SpecialistProfile create(UUID userId, LocalDate dateOfBirth, RegistrationNumber registrationNumber,
                                           Presentation presentation, SpecialistType specialistType, Money sessionPrice,
                                           String externalPayoutAccountId) {
        if (userId == null) throw new IllegalArgumentException("User ID cannot be null");
        return SpecialistProfile.builder()
                .userId(userId)
                .dateOfBirth(dateOfBirth)
                .registrationNumber(registrationNumber)
                .presentation(presentation)
                .specialistType(specialistType)
                .sessionPrice(sessionPrice)
                .externalPayoutAccountId(externalPayoutAccountId)
                .build();
    }

    public static SpecialistProfile restore(UUID userId, RegistrationNumber registrationNumber, Presentation presentation, String externalPayoutAccountId) {
        return restore(userId, null, registrationNumber, presentation, externalPayoutAccountId);
    }

    public static SpecialistProfile restore(UUID userId, LocalDate dateOfBirth, RegistrationNumber registrationNumber,
                                            Presentation presentation, String externalPayoutAccountId) {
        return SpecialistProfile.builder()
                .userId(userId)
                .dateOfBirth(dateOfBirth)
                .registrationNumber(registrationNumber)
                .presentation(presentation)
                .externalPayoutAccountId(externalPayoutAccountId)
                .build();
    }

    public boolean canReceivePayments(){
        return externalPayoutAccountId != null && !externalPayoutAccountId.isBlank();
    }

    public void updatePresentation(Presentation presentation) {
        this.presentation = presentation;
    }

    public void updateDateOfBirth(LocalDate dateOfBirth) {
        if (dateOfBirth == null) throw new IllegalArgumentException("Date of birth cannot be null");
        this.dateOfBirth = dateOfBirth;
    }

    public void updateProfessionalDetails(SpecialistType specialistType, Money sessionPrice) {
        if (sessionPrice != null && !sessionPrice.isPositive()) {
            throw new IllegalArgumentException("Session price must be positive");
        }

        if (specialistType != null) {
            this.specialistType = specialistType;
        }
        if (sessionPrice != null) {
            this.sessionPrice = sessionPrice;
        }
    }
}
