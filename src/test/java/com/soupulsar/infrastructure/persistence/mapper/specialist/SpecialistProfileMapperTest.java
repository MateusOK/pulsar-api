package com.soupulsar.infrastructure.persistence.mapper.specialist;

import com.soupulsar.domain.model.specialist.SpecialistProfile;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpecialistProfileMapperTest {

    @Test
    void preservesDateOfBirthWhenMappingToEntityAndBack() {
        LocalDate birthday = LocalDate.of(1990, 1, 1);
        SpecialistProfile profile = SpecialistProfile.builder()
                .userId(UUID.randomUUID())
                .dateOfBirth(birthday)
                .build();

        SpecialistProfile restoredProfile = SpecialistProfileMapper.toModel(SpecialistProfileMapper.toEntity(profile));

        assertEquals(birthday, restoredProfile.getDateOfBirth());
    }
}
