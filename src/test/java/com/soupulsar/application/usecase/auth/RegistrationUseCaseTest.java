package com.soupulsar.application.usecase.auth;

import com.soupulsar.application.dto.request.RegistrationRequest;
import com.soupulsar.application.security.PasswordHasher;
import com.soupulsar.domain.model.enums.UserRole;
import com.soupulsar.domain.repository.ClientProfileRepository;
import com.soupulsar.domain.repository.SpecialistProfileRepository;
import com.soupulsar.domain.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class RegistrationUseCaseTest {

    @Mock UserRepository userRepository;
    @Mock ClientProfileRepository clientProfileRepository;
    @Mock SpecialistProfileRepository specialistProfileRepository;
    @Mock PasswordHasher passwordHasher;
    @InjectMocks RegistrationUseCase useCase;

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CLIENT", "SPECIALIST"})
    void rejectsUnderageUsersDuringRegistration(UserRole role) {
        RegistrationRequest request = new RegistrationRequest(null, null, null, null,
                null, role, null, LocalDate.now().minusYears(18).plusDays(1),
                null, null, null, null, null, null);

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(request));

        verifyNoInteractions(userRepository, clientProfileRepository, specialistProfileRepository, passwordHasher);
    }
}
