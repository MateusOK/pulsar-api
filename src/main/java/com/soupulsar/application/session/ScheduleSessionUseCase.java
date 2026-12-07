package com.soupulsar.application.session;

import com.soupulsar.application.dto.request.ScheduleSessionRequest;
import com.soupulsar.application.dto.response.ScheduleSessionResponse;
import com.soupulsar.application.session.shared.SessionAvailabilityChecker;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.exceptions.UserNotFoundException;
import com.soupulsar.domain.model.enums.UserRole;
import com.soupulsar.domain.model.enums.UserStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.model.user.User;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ScheduleSessionUseCase {

    private final SessionRepository sessionRepository;
    private final SessionAvailabilityChecker sessionAvailabilityChecker;
    private final SecurityUtils securityUtils;
    private final UserRepository userRepository;

    public ScheduleSessionResponse execute(ScheduleSessionRequest request) {
        var clientId = securityUtils.getCurrentUserId();
        if (request.clientId() != null && !request.clientId().equals(clientId)) {
            throw new IllegalArgumentException("The client ID must match the authenticated user.");
        }

        userRepository.findById(clientId)
                .orElseThrow(() -> new UserNotFoundException(clientId));
        User specialist = userRepository.findById(request.specialistId())
                .orElseThrow(() -> new UserNotFoundException(request.specialistId()));
        if (specialist.getRole() != UserRole.SPECIALIST || specialist.getStatus() != UserStatus.ACTIVE) {
            throw new IllegalArgumentException("The requested user is not an active specialist.");
        }

        sessionAvailabilityChecker.validate(request.specialistId(), request.startTime(), request.endTime(), null);

        Session savedSession = sessionRepository.save(Session.scheduleSession(
                request.specialistId(),
                clientId,
                request.startTime(),
                request.endTime()
        ));

        return new ScheduleSessionResponse(savedSession);
    }
}