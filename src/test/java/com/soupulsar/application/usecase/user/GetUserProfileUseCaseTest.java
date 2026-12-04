package com.soupulsar.application.usecase.user;

import com.soupulsar.application.dto.response.SpecialistProfileResponse;
import com.soupulsar.application.utils.SecurityUtils;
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
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        SpecialistType specialistType = SpecialistType.PSICOLOGO;
        Money sessionPrice = new Money(new BigDecimal("150.00"));
        User user = mock(User.class);
        when(securityUtils.getCurrentUserId()).thenReturn(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(user.getRole()).thenReturn(UserRole.SPECIALIST);
        when(user.getAddress()).thenReturn(Address.builder().build());
        SpecialistProfile profile = SpecialistProfile.create(userId, null, Presentation.builder().build(),
                specialistType, sessionPrice, null);
        when(specialistProfileRepository.findById(userId)).thenReturn(Optional.of(profile));

        GetUserProfileUseCase useCase = new GetUserProfileUseCase(
                clientProfileRepository, specialistProfileRepository, userRepository, securityUtils);

        SpecialistProfileResponse response = (SpecialistProfileResponse) useCase.execute();

        assertEquals(specialistType, response.specialistType());
        assertEquals(sessionPrice, response.sessionPrice());
    }
}