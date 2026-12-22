package com.soupulsar.application.specialist;

import com.soupulsar.application.dto.response.DailyAvailabilityResponse;
import com.soupulsar.application.dto.response.TimeSlot;
import com.soupulsar.domain.model.availability.Availability;
import com.soupulsar.domain.model.availability.AvailabilityBlock;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.AvailabilityBlockRepository;
import com.soupulsar.domain.repository.AvailabilityRepository;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository;
import com.soupulsar.infrastructure.persistence.entity.booking.ScheduleOccupancyEntity;
import lombok.RequiredArgsConstructor;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
public class GetDailyAvailabilityUseCase {

    private static final Duration SESSION_DURATION = Duration.ofMinutes(50);
    private static final Duration BREAK_INTERVAL = Duration.ofMinutes(10);

    private final SessionRepository sessionRepository;
    private final AvailabilityRepository availabilityRepository;
    private final AvailabilityBlockRepository availabilityBlockRepository;
    private final ScheduleOccupancyJpaRepository occupancyRepository;
    private final Clock clock;

    public DailyAvailabilityResponse execute(UUID specialistId, LocalDate date) {

        List<Availability> availabilities = availabilityRepository.findBySpecialistIdAndDayOfWeek(specialistId, date.getDayOfWeek());
        if (availabilities.isEmpty()) return new DailyAvailabilityResponse(date, List.of());

        List<Session> sessions = sessionRepository.findBySpecialistIdAndDate(specialistId, date);
        List<ScheduleOccupancyEntity> occupancies = occupancyRepository.findActiveOverlapping(
                specialistId, date.atStartOfDay(), date.plusDays(1).atStartOfDay());
        List<AvailabilityBlock> availabilityBlocks = availabilityBlockRepository.findAllBySpecialistId(specialistId);

        List<TimeSlot> timeSlots = generateTimeSlots(availabilities, sessions, occupancies, availabilityBlocks, date);
        LocalDateTime now = LocalDateTime.now(clock);
        timeSlots = timeSlots.stream()
                .filter(timeSlot -> LocalDateTime.of(date, timeSlot.start()).isAfter(now))
                .toList();

        return new DailyAvailabilityResponse(date, timeSlots);
    }


    private List<TimeSlot> generateTimeSlots(
            List<Availability> availabilities,
            List<Session> sessions,
            List<ScheduleOccupancyEntity> occupancies,
            List<AvailabilityBlock> availabilityBlocks,
            LocalDate date
    ) {
        List<TimeSlot> timeSlots = new ArrayList<>();

        for (Availability availability : availabilities) {
            LocalTime current = availability.getStartTime();

            while (!current.plus(SESSION_DURATION).isAfter(availability.getEndTime())) {
                LocalTime slotStart = current;
                LocalTime slotEnd = current.plus(SESSION_DURATION);

                LocalDateTime slotStartAt = LocalDateTime.of(date, slotStart);
                LocalDateTime slotEndAt = LocalDateTime.of(date, slotEnd);
                boolean isBlocked = availabilityBlocks.stream().anyMatch(block ->
                        slotStartAt.isBefore(block.getEndsAt()) && slotEndAt.isAfter(block.getStartsAt())
                );

                boolean isBooked = sessions.stream().anyMatch(session -> {
                    LocalTime sessionStart = session.getStartAt().toLocalTime();
                    LocalTime sessionEnd = session.getEndAt().toLocalTime();

                    LocalTime sessionStartWithBuffer = sessionStart.minus(BREAK_INTERVAL);
                    LocalTime sessionEndWithBuffer = sessionEnd.plus(BREAK_INTERVAL);

                    return slotStart.isBefore(sessionEndWithBuffer) && slotEnd.isAfter(sessionStartWithBuffer);
                });
                isBooked = isBooked || occupancies.stream().anyMatch(occupancy -> {
                    LocalDateTime occupiedStart = occupancy.getStartAt();
                    LocalDateTime occupiedEnd = occupancy.getEndAt();
                    if ("CONFIRMED".equals(occupancy.getStatus())) {
                        occupiedStart = occupiedStart.minus(BREAK_INTERVAL);
                        occupiedEnd = occupiedEnd.plus(BREAK_INTERVAL);
                    }
                    return slotStartAt.isBefore(occupiedEnd) && slotEndAt.isAfter(occupiedStart);
                });

                if (!isBlocked) {
                    timeSlots.add(new TimeSlot(slotStart, slotEnd, isBooked));
                }

                current = slotEnd.plus(BREAK_INTERVAL);
            }
        }

        return timeSlots;
    }

}
