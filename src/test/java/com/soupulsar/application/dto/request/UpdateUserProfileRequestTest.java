package com.soupulsar.application.dto.request;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.soupulsar.domain.model.enums.SpecialistType;
import com.soupulsar.domain.model.vo.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UpdateUserProfileRequestTest {

    @Test
    void deserializesSpecialistTypeAndSessionPriceFromJson() throws Exception {
        String json = """
                {
                  "specialistType": "PSIQUIATRA",
                  "sessionPrice": 200.00
                }
                """;

        UpdateUserProfileRequest request = new ObjectMapper().readValue(json, UpdateUserProfileRequest.class);

        assertEquals(SpecialistType.PSIQUIATRA, request.specialistType());
        assertEquals(new Money(new BigDecimal("200.00")), request.sessionPrice());
    }
}