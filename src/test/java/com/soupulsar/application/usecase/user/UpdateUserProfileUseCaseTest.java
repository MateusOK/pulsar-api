package com.soupulsar.application.usecase.user;

import com.soupulsar.application.dto.request.UpdateUserProfileRequest;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.model.client.ClientProfile;
import com.soupulsar.domain.model.enums.SpecialistType;
import com.soupulsar.domain.model.enums.UserRole;
import com.soupulsar.domain.model.enums.UserStatus;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UpdateUserProfileUseCaseTest {
    @Mock UserRepository userRepository;
    @Mock ClientProfileRepository clientProfileRepository;
    @Mock SecurityUtils securityUtils;
    @Mock SpecialistProfileRepository specialistProfileRepository;
    @InjectMocks UpdateUserProfileUseCase useCase;

    @Test
    void updatesSpecialistPresentationAndKeepsOmittedFields() {
        UUID id = UUID.randomUUID();
        User user = mock(User.class);
        when(user.getUserId()).thenReturn(id);
        when(user.getRole()).thenReturn(UserRole.SPECIALIST);
        when(securityUtils.getCurrentUser()).thenReturn(user);
        Presentation old = Presentation.builder().about("old").personalDescription("bio").build();
        SpecialistProfile profile = SpecialistProfile.create(id, null, old, null, null, null);
        when(specialistProfileRepository.findById(id)).thenReturn(Optional.of(profile));

        useCase.execute(new UpdateUserProfileRequest(null, null, null, null, null,
                "new about", null, null, null, List.of("education"),
                List.of("specialty"), List.of("approach"), null, null, null));

        ArgumentCaptor<SpecialistProfile> saved = ArgumentCaptor.forClass(SpecialistProfile.class);
        verify(specialistProfileRepository).save(saved.capture());
        verifyNoInteractions(clientProfileRepository);
        assertEquals("new about", saved.getValue().getPresentation().getAbout());
        assertEquals("bio", saved.getValue().getPresentation().getPersonalDescription());
        assertEquals(List.of("education"), saved.getValue().getPresentation().getAcademicHistory());
        assertEquals(List.of("specialty"), saved.getValue().getPresentation().getSpecializations());
        assertEquals(List.of("approach"), saved.getValue().getPresentation().getTherapeuticApproaches());
    }

    @Test
    void updatesOnlyFieldsProvidedInPartialSpecialistRequest() {
        UUID id = UUID.randomUUID();
        Address address = Address.builder().city("São Paulo").build();
        User user = User.restore(id, "Specialist Name", "12345678900", "11999999999",
                "specialist@example.com", "password-hash", UserRole.SPECIALIST, UserStatus.ACTIVE, address);
        when(securityUtils.getCurrentUser()).thenReturn(user);
        Presentation previous = Presentation.builder().about("about").personalDescription("bio")
                .presentationVideoUrl("video").base64Image("image")
                .academicHistory(List.of("degree")).specializations(List.of("specialty"))
                .therapeuticApproaches(List.of("approach")).build();
        SpecialistProfile profile = SpecialistProfile.create(
                id, null, previous, SpecialistType.PSICOLOGO, new Money(new BigDecimal("150.00")), null);
        when(specialistProfileRepository.findById(id)).thenReturn(Optional.of(profile));

        useCase.execute(specialistRequest("updated about", null, null));

        ArgumentCaptor<SpecialistProfile> saved = ArgumentCaptor.forClass(SpecialistProfile.class);
        verify(specialistProfileRepository).save(saved.capture());
        Presentation updated = saved.getValue().getPresentation();
        assertEquals("updated about", updated.getAbout());
        assertEquals("bio", updated.getPersonalDescription());
        assertEquals("video", updated.getPresentationVideoUrl());
        assertEquals("image", updated.getBase64Image());
        assertEquals(List.of("degree"), updated.getAcademicHistory());
        assertEquals(List.of("specialty"), updated.getSpecializations());
        assertEquals(List.of("approach"), updated.getTherapeuticApproaches());
        assertEquals(SpecialistType.PSICOLOGO, saved.getValue().getSpecialistType());
        assertEquals(new Money(new BigDecimal("150.00")), saved.getValue().getSessionPrice());
        assertEquals("Specialist Name", user.getName());
        assertEquals("specialist@example.com", user.getEmail());
        assertEquals("11999999999", user.getTelephone());
        assertEquals(address, user.getAddress());
    }

    @Test
    void clientCannotChangeSpecialistProfileFields() {
        UUID id = UUID.randomUUID();
        User user = mock(User.class);
        when(user.getUserId()).thenReturn(id);
        when(user.getRole()).thenReturn(UserRole.CLIENT);
        when(securityUtils.getCurrentUser()).thenReturn(user);
        ClientProfile clientProfile = mock(ClientProfile.class);
        when(clientProfileRepository.findById(id)).thenReturn(Optional.of(clientProfile));

        useCase.execute(new UpdateUserProfileRequest(null, null, null, null, null,
                "attempted about change", null, null, null, List.of("degree"),
                List.of("specialty"), List.of("approach"), null, null, null));

        verifyNoInteractions(specialistProfileRepository);
        verify(clientProfileRepository).save(clientProfile);
        verify(userRepository).save(user);
    }

    @Test
    void updatesSpecialistTypeWithoutChangingSessionPrice() {
        UUID id = UUID.randomUUID();
        Money previousPrice = new Money(new BigDecimal("150.00"));
        givenSpecialistProfile(id, previousPrice);

        useCase.execute(specialistRequest(null, SpecialistType.PSIQUIATRA, null));

        ArgumentCaptor<SpecialistProfile> saved = ArgumentCaptor.forClass(SpecialistProfile.class);
        verify(specialistProfileRepository).save(saved.capture());
        assertEquals(SpecialistType.PSIQUIATRA, saved.getValue().getSpecialistType());
        assertEquals(previousPrice, saved.getValue().getSessionPrice());
    }

    @Test
    void updatesSessionPriceWithoutChangingSpecialistType() {
        UUID id = UUID.randomUUID();
        Money newPrice = new Money(new BigDecimal("200.00"));
        givenSpecialistProfile(id, new Money(new BigDecimal("150.00")));

        useCase.execute(specialistRequest(null, null, newPrice));

        ArgumentCaptor<SpecialistProfile> saved = ArgumentCaptor.forClass(SpecialistProfile.class);
        verify(specialistProfileRepository).save(saved.capture());
        assertEquals(SpecialistType.PSICOLOGO, saved.getValue().getSpecialistType());
        assertEquals(newPrice, saved.getValue().getSessionPrice());
    }

    @Test
    void updatesSpecialistTypeAndSessionPriceTogether() {
        UUID id = UUID.randomUUID();
        SpecialistType newType = SpecialistType.PSIQUIATRA;
        Money newPrice = new Money(new BigDecimal("200.00"));
        givenSpecialistProfile(id, new Money(new BigDecimal("150.00")));

        useCase.execute(specialistRequest(null, newType, newPrice));

        ArgumentCaptor<SpecialistProfile> saved = ArgumentCaptor.forClass(SpecialistProfile.class);
        verify(specialistProfileRepository).save(saved.capture());
        assertEquals(newType, saved.getValue().getSpecialistType());
        assertEquals(newPrice, saved.getValue().getSessionPrice());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.00", "-1.00"})
    void rejectsNonPositiveSessionPrice(String value) {
        UUID id = UUID.randomUUID();
        givenSpecialistProfile(id, new Money(new BigDecimal("150.00")));

        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(specialistRequest(null, null, new Money(new BigDecimal(value)))));
        verify(specialistProfileRepository, never()).save(any());
    }

    @Test
    void clientCannotUpdateSpecialistTypeOrSessionPrice() {
        User user = mock(User.class);
        when(user.getRole()).thenReturn(UserRole.CLIENT);
        when(securityUtils.getCurrentUser()).thenReturn(user);

        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(specialistRequest(null, SpecialistType.PSIQUIATRA,
                        new Money(new BigDecimal("200.00")))));

        verifyNoInteractions(clientProfileRepository, specialistProfileRepository, userRepository);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CLIENT", "SPECIALIST"})
    void updatesDateOfBirthForAdultUsers(UserRole role) {
        UUID id = UUID.randomUUID();
        LocalDate dateOfBirth = LocalDate.now().minusYears(18);
        User user = mock(User.class);
        when(user.getUserId()).thenReturn(id);
        when(user.getRole()).thenReturn(role);
        when(securityUtils.getCurrentUser()).thenReturn(user);

        if (role == UserRole.CLIENT) {
            ClientProfile profile = ClientProfile.restore(id, dateOfBirth.minusYears(1), null);
            when(clientProfileRepository.findById(id)).thenReturn(Optional.of(profile));

            useCase.execute(profileUpdateRequest(dateOfBirth));

            verify(clientProfileRepository).save(profile);
            verify(specialistProfileRepository, never()).save(any());
            assertEquals(dateOfBirth, profile.getDateOfBirth());
        } else {
            SpecialistProfile profile = SpecialistProfile.create(id, dateOfBirth.minusYears(1), null,
                    null, null, null, null);
            when(specialistProfileRepository.findById(id)).thenReturn(Optional.of(profile));

            useCase.execute(profileUpdateRequest(dateOfBirth));

            verify(specialistProfileRepository).save(profile);
            verify(clientProfileRepository, never()).save(any());
            assertEquals(dateOfBirth, profile.getDateOfBirth());
        }
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CLIENT", "SPECIALIST"})
    void rejectsUnderageDateOfBirthForBothProfileTypes(UserRole role) {
        LocalDate underageBirthday = LocalDate.now().minusYears(18).plusDays(1);
        User user = mock(User.class);
        when(user.getRole()).thenReturn(role);
        when(securityUtils.getCurrentUser()).thenReturn(user);

        assertThrows(IllegalArgumentException.class,
                () -> useCase.execute(profileUpdateRequest(underageBirthday)));

        verify(userRepository, never()).save(any());
        verify(clientProfileRepository, never()).save(any());
        verify(specialistProfileRepository, never()).save(any());
    }

    private void givenSpecialistProfile(UUID id, Money sessionPrice) {
        User user = mock(User.class);
        when(user.getUserId()).thenReturn(id);
        when(user.getRole()).thenReturn(UserRole.SPECIALIST);
        when(securityUtils.getCurrentUser()).thenReturn(user);
        SpecialistProfile profile = SpecialistProfile.create(id, null, Presentation.builder().build(),
                SpecialistType.PSICOLOGO, sessionPrice, null);
        when(specialistProfileRepository.findById(id)).thenReturn(Optional.of(profile));
    }

    private UpdateUserProfileRequest specialistRequest(
            String about,
            SpecialistType specialistType,
            Money sessionPrice
    ) {
        return new UpdateUserProfileRequest(null, null, null, null, null,
                about, null, null, null, null, null, null, specialistType, sessionPrice, null);
    }

    private UpdateUserProfileRequest profileUpdateRequest(LocalDate dateOfBirth) {
        return new UpdateUserProfileRequest(null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, dateOfBirth);
    }
}
