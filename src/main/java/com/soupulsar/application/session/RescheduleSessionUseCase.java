package com.soupulsar.application.session;

import com.soupulsar.application.dto.request.RescheduleSessionRequest;
import com.soupulsar.application.dto.response.ScheduleSessionResponse;
import com.soupulsar.application.session.shared.SessionAvailabilityChecker;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.event.SessionRescheduledEvent;
import com.soupulsar.domain.exceptions.SessionNotFoundException;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.SessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@RequiredArgsConstructor
public class RescheduleSessionUseCase {

    private final SecurityUtils securityUtils;
    private final SessionRepository sessionRepository;
    private final SessionAvailabilityChecker sessionAvailabilityChecker;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public ScheduleSessionResponse execute(RescheduleSessionRequest request) {

        UUID userId = securityUtils.getCurrentUserId();

        Session session = sessionRepository.findBySessionId(request.sessionId())
                .orElseThrow(() -> new SessionNotFoundException(request.sessionId()));

        if (!session.getSpecialistId().equals(userId)){
            throw new IllegalArgumentException("You are not authorized to reschedule this session");
        }

        sessionAvailabilityChecker.validate(session.getSpecialistId(), request.startTime(), request.endTime(), session.getSessionId());

        LocalDateTime previousStartAt = session.getStartAt();
        session.rescheduleSession(request.startTime(), request.endTime());

        Session savedSession = sessionRepository.save(session);
        eventPublisher.publishEvent(new SessionRescheduledEvent(savedSession, previousStartAt));

        return new ScheduleSessionResponse(savedSession);
    }
}