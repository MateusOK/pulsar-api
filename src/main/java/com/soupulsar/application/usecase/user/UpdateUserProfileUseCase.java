package com.soupulsar.application.usecase.user;

import com.soupulsar.application.dto.request.UpdateUserProfileRequest;
import com.soupulsar.application.utils.DateOfBirthValidator;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.model.client.ClientProfile;
import com.soupulsar.domain.model.enums.UserRole;
import com.soupulsar.domain.model.specialist.SpecialistProfile;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.domain.model.vo.Presentation;
import com.soupulsar.domain.repository.ClientProfileRepository;
import com.soupulsar.domain.repository.SpecialistProfileRepository;
import com.soupulsar.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class UpdateUserProfileUseCase {

    private final SecurityUtils securityUtils;
    private final UserRepository userRepository;
    private final ClientProfileRepository clientProfileRepository;
    private final SpecialistProfileRepository specialistProfileRepository;

    @Transactional
    public void execute(UpdateUserProfileRequest request) {
        var user = securityUtils.getCurrentUser();

        ensureSpecialistFieldsAllowed(user, request);
        DateOfBirthValidator.validateAdult(request.dateOfBirth());

        switch (user.getRole()) {
            case SPECIALIST -> updateSpecialistProfile(user, request);
            case CLIENT -> updateClientProfile(user, request);
            default -> throw new IllegalArgumentException("Unsupported user role");
        }
    }

    private void updateSpecialistProfile(
            User user,
            UpdateUserProfileRequest request
    ) {
        var profile = specialistProfileRepository.findById(user.getUserId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Specialist profile not found"
                ));

        updateSpecialistProfileData(profile, request);
        updateUserData(user, request);

        userRepository.save(user);
        specialistProfileRepository.save(profile);
    }

    private void updateSpecialistProfileData(
            SpecialistProfile profile,
            UpdateUserProfileRequest request
    ) {
        if (request.dateOfBirth() != null) {
            profile.updateDateOfBirth(request.dateOfBirth());
        }
        profile.updateProfessionalDetails(request.specialistType(), request.sessionPrice());
        var current = profile.getPresentation();

        if (current == null) {
            current = Presentation.builder().build();
        }

        var updatedPresentation = Presentation.builder()
                .about(valueOrCurrent(
                        request.about(),
                        current.getAbout()
                ))
                .personalDescription(valueOrCurrent(
                        request.personalDescription(),
                        current.getPersonalDescription()
                ))
                .presentationVideoUrl(valueOrCurrent(
                        request.presentationVideoUrl(),
                        current.getPresentationVideoUrl()
                ))
                .base64Image(valueOrCurrent(
                        request.base64Image(),
                        current.getBase64Image()
                ))
                .academicHistory(valueOrCurrent(
                        request.education(),
                        current.getAcademicHistory()
                ))
                .specializations(valueOrCurrent(
                        request.clinicalSpecialties(),
                        current.getSpecializations()
                ))
                .therapeuticApproaches(valueOrCurrent(
                        request.therapeuticApproaches(),
                        current.getTherapeuticApproaches()
                ))
                .build();

        profile.updatePresentation(updatedPresentation);
    }

    private void updateClientProfile(
            User user,
            UpdateUserProfileRequest request
    ) {
        var profile = clientProfileRepository.findById(user.getUserId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "Client profile not found"
                ));

        updateUserData(user, request);
        updateClientProfileData(profile, request);

        userRepository.save(user);
        clientProfileRepository.save(profile);
    }

    private void updateUserData(
            User user,
            UpdateUserProfileRequest request
    ) {
        updateEmail(user, request.email());

        user.setAddress(valueOrCurrent(
                request.address(),
                user.getAddress()
        ));

        user.setName(valueOrCurrent(
                request.name(),
                user.getName()
        ));

        user.setTelephone(valueOrCurrent(
                request.phone(),
                user.getTelephone()
        ));
    }

    private void ensureSpecialistFieldsAllowed(
            User user,
            UpdateUserProfileRequest request
    ) {
        if (user.getRole() != UserRole.SPECIALIST
                && (request.specialistType() != null || request.sessionPrice() != null)) {
            throw new IllegalArgumentException("Only specialists can update specialist profile fields");
        }
    }

    private void updateClientProfileData(
            ClientProfile profile,
            UpdateUserProfileRequest request
    ) {
        if (request.dateOfBirth() != null) {
            profile.updateDateOfBirth(request.dateOfBirth());
        }
        profile.setEmergencyContact(valueOrCurrent(
                request.emergencyContact(),
                profile.getEmergencyContact()
        ));
    }

    private void updateEmail(
            User user,
            String newEmail
    ) {
        if (newEmail == null || newEmail.equals(user.getEmail())) {
            return;
        }

        if (userRepository.existsByEmail(newEmail)) {
            throw new IllegalArgumentException("Email already exists");
        }

        user.setEmail(newEmail);
    }

    private <T> T valueOrCurrent(
            T newValue,
            T currentValue
    ) {
        return newValue != null ? newValue : currentValue;
    }
}