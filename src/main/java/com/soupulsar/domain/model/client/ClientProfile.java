package com.soupulsar.domain.model.client;

import com.soupulsar.domain.model.vo.EmergencyContact;
import lombok.*;

import java.time.LocalDate;
import java.util.UUID;

@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Getter
@Setter
@Builder
public class ClientProfile {

    private final UUID userId;
    private LocalDate dateOfBirth;
    private EmergencyContact emergencyContact;
    private String externalCustomerId;


    public static ClientProfile create(UUID userId, LocalDate dateOfBirth, EmergencyContact emergencyContact) {
        if (userId == null) throw new IllegalArgumentException("User ID cannot be null");
        if (dateOfBirth == null) throw new IllegalArgumentException("Date of birth cannot be null");
        if (emergencyContact == null) throw new IllegalArgumentException("Emergency contact cannot be null");
        return ClientProfile.builder()
                .userId(userId)
                .dateOfBirth(dateOfBirth)
                .emergencyContact(emergencyContact)
                .build();
    }

    public static ClientProfile restore(UUID userId, LocalDate dateOfBirth, EmergencyContact emergencyContact) {
        return ClientProfile.builder()
                .userId(userId)
                .dateOfBirth(dateOfBirth)
                .emergencyContact(emergencyContact)
                .build();
    }

    public void updateDateOfBirth(LocalDate dateOfBirth) {
        if (dateOfBirth == null) throw new IllegalArgumentException("Date of birth cannot be null");
        this.dateOfBirth = dateOfBirth;
    }

    public boolean hasExternalCustomerId() {return this.externalCustomerId != null && !this.externalCustomerId.isBlank();}

    public void attachExternalCustomerId(String externalCustomerId) {
        if (this.externalCustomerId != null && !this.externalCustomerId.isBlank()) {
            throw new IllegalStateException("External Customer Id is already attached");
        }
        if (externalCustomerId == null || externalCustomerId.isBlank()) {
            throw new IllegalArgumentException("External Customer Id cannot be null or blank");
        }
        this.externalCustomerId = externalCustomerId;
    }
}