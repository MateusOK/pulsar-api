package com.soupulsar.application.session;

import com.soupulsar.application.dto.request.RescheduleSessionRequest;
import com.soupulsar.application.dto.response.ScheduleSessionResponse;
import com.soupulsar.application.session.RescheduleSessionUseCase;
import com.soupulsar.application.session.shared.SessionAvailabilityChecker;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.event.SessionRescheduledEvent;
import com.soupulsar.domain.exceptions.SessionNotFoundException;
import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.infrastructure.persistence.entity.booking.ScheduleOccupancyEntity;
import com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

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
import static org.mockito.Mockito.when;

class RescheduleSessionUseCaseTest {

    private SecurityUtils securityUtils;
    private SessionRepository sessionRepository;
    private SessionAvailabilityChecker sessionAvailabilityChecker;
    private ApplicationEventPublisher eventPublisher;
    private ScheduleOccupancyJpaRepository occupancyRepository;
    private RescheduleSessionUseCase useCase;

    @BeforeEach
    void setUp() {
        securityUtils = mock(SecurityUtils.class);
        sessionRepository = mock(SessionRepository.class);
        sessionAvailabilityChecker = mock(SessionAvailabilityChecker.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        occupancyRepository = mock(ScheduleOccupancyJpaRepository.class);
        useCase = new RescheduleSessionUseCase(securityUtils, sessionRepository, sessionAvailabilityChecker, eventPublisher, occupancyRepository);
    }

    @Test
    void shouldRescheduleSessionWhenUserIsAuthorizedAndSlotIsAvailable() {
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        LocalDateTime originalStart = LocalDateTime.of(2024, 6, 10, 10, 0);
        LocalDateTime originalEnd = LocalDateTime.of(2024, 6, 10, 11, 0);
        LocalDateTime newStart = LocalDateTime.of(2024, 6, 10, 12, 0);
        LocalDateTime newEnd = LocalDateTime.of(2024, 6, 10, 13, 0);

        Session session = Session.restore(sessionId, specialistId, clientId, originalStart, originalEnd, SessionStatus.CONFIRMED);
        RescheduleSessionRequest request = new RescheduleSessionRequest(sessionId, newStart, newEnd);

        when(securityUtils.getCurrentUserId()).thenReturn(specialistId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepository.save(session)).thenReturn(session);
        ScheduleOccupancyEntity occupancy = new ScheduleOccupancyEntity();
        when(occupancyRepository.findBySessionIdForUpdate(sessionId)).thenReturn(Optional.of(occupancy));

        ScheduleSessionResponse response = useCase.execute(request);

        assertNotNull(response);
        assertEquals(sessionId, response.sessionId());
        assertEquals(newStart, session.getStartAt());
        assertEquals(newEnd, session.getEndAt());
        verify(sessionAvailabilityChecker).validate(specialistId, newStart, newEnd, sessionId);
        verify(sessionRepository).save(session);
        verify(occupancyRepository).saveAndFlush(occupancy);

        ArgumentCaptor<SessionRescheduledEvent> captor = ArgumentCaptor.forClass(SessionRescheduledEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        SessionRescheduledEvent event = captor.getValue();
        assertEquals(sessionId, event.sessionId());
        assertEquals(clientId, event.clientId());
        assertEquals(originalStart, event.previousStartAt());
        assertEquals(newStart, event.newStartAt());
        assertEquals(newEnd, event.newEndAt());
    }

    @Test
    void shouldThrowWhenUserIsNotAuthorizedToReschedule() {
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID anotherUserId = UUID.randomUUID();

        Session session = Session.restore(sessionId, specialistId, clientId,
                LocalDateTime.of(2024, 6, 10, 10, 0),
                LocalDateTime.of(2024, 6, 10, 11, 0),
                SessionStatus.CONFIRMED);

        when(securityUtils.getCurrentUserId()).thenReturn(anotherUserId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));

        RescheduleSessionRequest request = new RescheduleSessionRequest(sessionId,
                LocalDateTime.of(2024, 6, 10, 12, 0),
                LocalDateTime.of(2024, 6, 10, 13, 0));

        assertThrows(IllegalArgumentException.class, () -> useCase.execute(request));
        verify(sessionAvailabilityChecker, never()).validate(any(), any(), any(), any());
        verify(sessionRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void shouldThrowWhenSessionDoesNotExist() {
        UUID sessionId = UUID.randomUUID();
        when(securityUtils.getCurrentUserId()).thenReturn(UUID.randomUUID());
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.empty());

        RescheduleSessionRequest request = new RescheduleSessionRequest(sessionId,
                LocalDateTime.of(2024, 6, 10, 12, 0),
                LocalDateTime.of(2024, 6, 10, 13, 0));

        assertThrows(SessionNotFoundException.class, () -> useCase.execute(request));
    }

    @Test
    void shouldPropagateAvailabilityValidationFailure() {
        UUID specialistId = UUID.randomUUID();
        UUID clientId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();

        Session session = Session.restore(sessionId, specialistId, clientId,
                LocalDateTime.of(2024, 6, 10, 10, 0),
                LocalDateTime.of(2024, 6, 10, 11, 0),
                SessionStatus.CONFIRMED);

        when(securityUtils.getCurrentUserId()).thenReturn(specialistId);
        when(sessionRepository.findBySessionId(sessionId)).thenReturn(Optional.of(session));
        doThrow(new IllegalArgumentException("The requested time slot overlaps with another session."))
                .when(sessionAvailabilityChecker)
                .validate(specialistId,
                        LocalDateTime.of(2024, 6, 10, 12, 0),
                        LocalDateTime.of(2024, 6, 10, 13, 0),
                        sessionId);

        RescheduleSessionRequest request = new RescheduleSessionRequest(sessionId,
                LocalDateTime.of(2024, 6, 10, 12, 0),
                LocalDateTime.of(2024, 6, 10, 13, 0));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> useCase.execute(request));
        assertEquals("The requested time slot overlaps with another session.", ex.getMessage());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }
}
