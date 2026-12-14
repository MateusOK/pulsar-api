package com.soupulsar.application.usecase.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.soupulsar.application.dto.response.ClientProfileResponse;
import com.soupulsar.application.dto.response.SpecialistProfileResponse;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.model.client.ClientProfile;
import com.soupulsar.domain.model.enums.SpecialistType;
import com.soupulsar.domain.model.enums.UserRole;
import com.soupulsar.domain.model.specialist.SpecialistProfile;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.domain.model.vo.Address;
import com.soupulsar.domain.model.vo.Money;
import com.soupulsar.domain.model.vo.Presentation;
import com.soupulsar.domain.repository.ClientProfileRepository;
import com.soupulsar.domain.repository.SpecialistProfileRepository;
import com.soupulsar.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GetUserProfileUseCaseTest {

    @Mock
    private ClientProfileRepository clientProfileRepository;

    @Mock
    private SpecialistProfileRepository specialistProfileRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private SecurityUtils securityUtils;

    @Test
    void includesSpecialistTypeAndSessionPriceInProfileResponse() {
        UUID userId = UUID.randomUUID();
        LocalDate birthday = LocalDate.of(1990, 1, 1);
        SpecialistType specialistType = SpecialistType.PSICOLOGO;
        Money sessionPrice = new Money(new BigDecimal("150.00"));
        User user = mock(User.class);
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(user.getRole()).thenReturn(UserRole.SPECIALIST);
        when(user.getAddress()).thenReturn(Address.builder().build());
        SpecialistProfile profile = SpecialistProfile.create(userId, birthday, null, Presentation.builder().build(),
                specialistType, sessionPrice, null);
        when(specialistProfileRepository.findById(userId)).thenReturn(Optional.of(profile));

        GetUserProfileUseCase useCase = new GetUserProfileUseCase(
                clientProfileRepository, specialistProfileRepository, userRepository, securityUtils);

        SpecialistProfileResponse response = (SpecialistProfileResponse) useCase.execute();

        assertEquals(specialistType, response.specialistType());
        assertEquals(sessionPrice, response.sessionPrice());
        assertEquals(birthday, response.birthday());
        assertTrue(new ObjectMapper().registerModule(new JavaTimeModule())
                .valueToTree(response).has("birthday"));
    }

    @Test
    void includesClientBirthdayInProfileResponse() {
        UUID userId = UUID.randomUUID();
        LocalDate birthday = LocalDate.of(1992, 4, 5);
        User user = mock(User.class);
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(user.getRole()).thenReturn(UserRole.CLIENT);
        when(user.getAddress()).thenReturn(Address.builder().build());
        ClientProfile profile = ClientProfile.builder().userId(userId).dateOfBirth(birthday).build();
        when(clientProfileRepository.findById(userId)).thenReturn(Optional.of(profile));

        GetUserProfileUseCase useCase = new GetUserProfileUseCase(
                clientProfileRepository, specialistProfileRepository, userRepository, securityUtils);

        ClientProfileResponse response = (ClientProfileResponse) useCase.execute();

        assertEquals(birthday, response.birthday());
    }
}