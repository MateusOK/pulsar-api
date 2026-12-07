package com.soupulsar.application.session;

import com.soupulsar.application.dto.request.ScheduleSessionRequest;
import com.soupulsar.application.dto.response.ScheduleSessionResponse;
import com.soupulsar.application.session.shared.SessionAvailabilityChecker;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.exceptions.AvailabilityNotFoundException;
import com.soupulsar.domain.exceptions.UserNotFoundException;
import com.soupulsar.domain.model.enums.UserRole;
import com.soupulsar.domain.model.enums.UserStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.domain.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ScheduleSessionUseCaseTest {

    private SessionRepository sessionRepository;
    private SessionAvailabilityChecker sessionAvailabilityChecker;
    private SecurityUtils securityUtils;
    private UserRepository userRepository;
    private ScheduleSessionUseCase useCase;

    @BeforeEach
    void setUp() {
        sessionRepository = mock(SessionRepository.class);
        sessionAvailabilityChecker = mock(SessionAvailabilityChecker.class);
        securityUtils = mock(SecurityUtils.class);
        userRepository = mock(UserRepository.class);
        useCase = new ScheduleSessionUseCase(sessionRepository, sessionAvailabilityChecker, securityUtils, userRepository);
    }

    @Test
    void shouldScheduleSessionWhenAvailabilityIsValid() {
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.of(2024, 6, 10, 10, 0);
        LocalDateTime end = LocalDateTime.of(2024, 6, 10, 11, 0);

        ScheduleSessionRequest request = new ScheduleSessionRequest(null, specialistId, start, end);

        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(userRepository.findById(clientId)).thenReturn(Optional.of(user(clientId, UserRole.CLIENT, UserStatus.ACTIVE)));
        when(userRepository.findById(specialistId)).thenReturn(Optional.of(user(specialistId, UserRole.SPECIALIST, UserStatus.ACTIVE)));
        when(sessionRepository.save(any(Session.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ScheduleSessionResponse response = useCase.execute(request);

        assertNotNull(response);
        assertEquals(clientId, response.clientId());
        verify(sessionAvailabilityChecker).validate(specialistId, start, end, null);
        verify(sessionRepository).save(any(Session.class));
        verify(userRepository).findById(clientId);
        verify(userRepository).findById(specialistId);
    }

    @Test
    void shouldRejectLegacyClientIdThatDoesNotMatchAuthenticatedUser() {
        UUID authenticatedClientId = UUID.randomUUID();
        UUID requestClientId = UUID.randomUUID();
        ScheduleSessionRequest request = new ScheduleSessionRequest(requestClientId, UUID.randomUUID(),
                LocalDateTime.of(2024, 6, 10, 10, 0), LocalDateTime.of(2024, 6, 10, 11, 0));
        when(securityUtils.getCurrentUserId()).thenReturn(authenticatedClientId);

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(request));

        verifyNoInteractions(userRepository, sessionAvailabilityChecker, sessionRepository);
    }

    @Test
    void shouldRejectWhenAuthenticatedClientDoesNotExist() {
        UUID clientId = UUID.randomUUID();
        ScheduleSessionRequest request = requestFor(UUID.randomUUID());
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(userRepository.findById(clientId)).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> useCase.execute(request));

        verify(userRepository, never()).findById(request.specialistId());
        verifyNoInteractions(sessionAvailabilityChecker, sessionRepository);
    }

    @Test
    void shouldRejectWhenSpecialistDoesNotExist() {
        UUID clientId = UUID.randomUUID();
        ScheduleSessionRequest request = requestFor(UUID.randomUUID());
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(userRepository.findById(clientId)).thenReturn(Optional.of(user(clientId, UserRole.CLIENT, UserStatus.ACTIVE)));
        when(userRepository.findById(request.specialistId())).thenReturn(Optional.empty());

        assertThrows(UserNotFoundException.class, () -> useCase.execute(request));

        verifyNoInteractions(sessionAvailabilityChecker, sessionRepository);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CLIENT", "ADMIN"})
    void shouldRejectUserWithoutSpecialistRole(UserRole role) {
        UUID clientId = UUID.randomUUID();
        UUID specialistId = UUID.randomUUID();
        ScheduleSessionRequest request = requestFor(specialistId);
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(userRepository.findById(clientId)).thenReturn(Optional.of(user(clientId, UserRole.CLIENT, UserStatus.ACTIVE)));
        when(userRepository.findById(specialistId)).thenReturn(Optional.of(user(specialistId, role, UserStatus.ACTIVE)));

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(request));

        verifyNoInteractions(sessionAvailabilityChecker, sessionRepository);
    }

    @Test
    void shouldRejectInactiveSpecialist() {
        UUID clientId = UUID.randomUUID();
        UUID specialistId = UUID.randomUUID();
        ScheduleSessionRequest request = requestFor(specialistId);
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(userRepository.findById(clientId)).thenReturn(Optional.of(user(clientId, UserRole.CLIENT, UserStatus.ACTIVE)));
        when(userRepository.findById(specialistId)).thenReturn(Optional.of(user(specialistId, UserRole.SPECIALIST, UserStatus.INACTIVE)));

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(request));

        verifyNoInteractions(sessionAvailabilityChecker, sessionRepository);
    }

    @Test
    void shouldThrowWhenAvailabilityValidationFails() {
        UUID clientId = UUID.randomUUID();
        UUID specialistId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.of(2024, 6, 10, 20, 0);
        LocalDateTime end = LocalDateTime.of(2024, 6, 10, 21, 0);

        ScheduleSessionRequest request = new ScheduleSessionRequest(clientId, specialistId, start, end);
        when(securityUtils.getCurrentUserId()).thenReturn(clientId);
        when(userRepository.findById(clientId)).thenReturn(Optional.of(user(clientId, UserRole.CLIENT, UserStatus.ACTIVE)));
        when(userRepository.findById(specialistId)).thenReturn(Optional.of(user(specialistId, UserRole.SPECIALIST, UserStatus.ACTIVE)));

        doThrow(new AvailabilityNotFoundException())
                .when(sessionAvailabilityChecker)
                .validate(specialistId, start, end, null);

        assertThrows(AvailabilityNotFoundException.class, () -> useCase.execute(request));
        verify(sessionRepository, never()).save(any(Session.class));
    }

    private static ScheduleSessionRequest requestFor(UUID specialistId) {
        return new ScheduleSessionRequest(null, specialistId,
                LocalDateTime.of(2024, 6, 10, 10, 0), LocalDateTime.of(2024, 6, 10, 11, 0));
    }

    private static User user(UUID id, UserRole role, UserStatus status) {
        return User.restore(id, "User", "12345678900", "11999999999", "user@example.com", "hash", role, status, null);
    }
}
