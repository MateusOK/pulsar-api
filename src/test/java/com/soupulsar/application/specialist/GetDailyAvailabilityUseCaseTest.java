package com.soupulsar.application.specialist;

import com.soupulsar.application.dto.response.DailyAvailabilityResponse;
import com.soupulsar.application.dto.response.TimeSlot;
import com.soupulsar.domain.model.availability.Availability;
import com.soupulsar.domain.model.availability.AvailabilityBlock;
import com.soupulsar.domain.model.enums.SessionStatus;
import com.soupulsar.domain.model.session.Session;
import com.soupulsar.domain.repository.AvailabilityBlockRepository;
import com.soupulsar.domain.repository.AvailabilityRepository;
import com.soupulsar.domain.repository.SessionRepository;
import com.soupulsar.infrastructure.persistence.entity.booking.ScheduleOccupancyEntity;
import com.soupulsar.infrastructure.persistence.repository.ScheduleOccupancyJpaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetDailyAvailabilityUseCaseTest {

    private static final ZoneId SAO_PAULO_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final LocalDate TODAY = LocalDate.of(2024, 6, 10);
    private static final UUID SPECIALIST_ID = UUID.randomUUID();
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2024-06-10T13:00:00Z"), SAO_PAULO_ZONE);

    private final SessionRepository sessionRepository = mock(SessionRepository.class);
    private final AvailabilityRepository availabilityRepository = mock(AvailabilityRepository.class);
    private final AvailabilityBlockRepository availabilityBlockRepository = mock(AvailabilityBlockRepository.class);
    private final ScheduleOccupancyJpaRepository occupancyRepository = mock(ScheduleOccupancyJpaRepository.class);

    private GetDailyAvailabilityUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new GetDailyAvailabilityUseCase(
                sessionRepository,
                availabilityRepository,
                availabilityBlockRepository,
                occupancyRepository,
                FIXED_CLOCK
        );
    }

    @Test
    void shouldOnlyReturnTodaySlotsStartingAfterCurrentTime() {
        givenAvailability(TODAY, LocalTime.of(8, 0), LocalTime.of(12, 0));

        DailyAvailabilityResponse response = useCase.execute(SPECIALIST_ID, TODAY);

        assertEquals(List.of(LocalTime.of(11, 0)), starts(response));
    }

    @Test
    void shouldExcludeTodaySlotStartingExactlyAtCurrentTime() {
        givenAvailability(TODAY, LocalTime.of(10, 0), LocalTime.of(10, 50));

        DailyAvailabilityResponse response = useCase.execute(SPECIALIST_ID, TODAY);

        assertTrue(response.slots().isEmpty());
    }

    @Test
    void shouldReturnAllSlotsForFutureDate() {
        LocalDate futureDate = TODAY.plusDays(1);
        givenAvailability(futureDate, LocalTime.of(8, 0), LocalTime.of(12, 0));

        DailyAvailabilityResponse response = useCase.execute(SPECIALIST_ID, futureDate);

        assertEquals(List.of(
                LocalTime.of(8, 0),
                LocalTime.of(9, 0),
                LocalTime.of(10, 0),
                LocalTime.of(11, 0)
        ), starts(response));
    }

    @Test
    void shouldNotReturnSlotsForPastDate() {
        LocalDate pastDate = TODAY.minusDays(1);
        givenAvailability(pastDate, LocalTime.of(8, 0), LocalTime.of(12, 0));

        DailyAvailabilityResponse response = useCase.execute(SPECIALIST_ID, pastDate);

        assertTrue(response.slots().isEmpty());
    }

    @Test
    void shouldReturnEmptySlotsWhenThereIsNoAvailability() {
        when(availabilityRepository.findBySpecialistIdAndDayOfWeek(SPECIALIST_ID, TODAY.getDayOfWeek()))
                .thenReturn(List.of());

        DailyAvailabilityResponse response = useCase.execute(SPECIALIST_ID, TODAY);

        assertTrue(response.slots().isEmpty());
        verify(sessionRepository, never()).findBySpecialistIdAndDate(SPECIALIST_ID, TODAY);
        verify(availabilityBlockRepository, never()).findAllBySpecialistId(SPECIALIST_ID);
    }

    @Test
    void shouldPreserveBookedSlotsAndExcludeSlotsOverlappingAvailabilityBlocks() {
        LocalDate futureDate = TODAY.plusDays(1);
        givenAvailability(futureDate, LocalTime.of(8, 0), LocalTime.of(12, 0));
        Session session = Session.restore(
                UUID.randomUUID(), SPECIALIST_ID, UUID.randomUUID(),
                LocalDateTime.of(futureDate, LocalTime.of(10, 0)),
                LocalDateTime.of(futureDate, LocalTime.of(10, 50)),
                SessionStatus.CONFIRMED
        );
        AvailabilityBlock block = AvailabilityBlock.create(
                SPECIALIST_ID,
                LocalDateTime.of(futureDate, LocalTime.of(8, 30)),
                LocalDateTime.of(futureDate, LocalTime.of(9, 0)),
                "Blocked"
        );
        when(sessionRepository.findBySpecialistIdAndDate(SPECIALIST_ID, futureDate)).thenReturn(List.of(session));
        when(availabilityBlockRepository.findAllBySpecialistId(SPECIALIST_ID)).thenReturn(List.of(block));

        DailyAvailabilityResponse response = useCase.execute(SPECIALIST_ID, futureDate);

        assertEquals(List.of(LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(11, 0)), starts(response));
        assertFalse(response.slots().get(0).isBooked());
        assertTrue(response.slots().get(1).isBooked());
        assertFalse(response.slots().get(2).isBooked());
    }

    @Test
    void shouldUseSaoPauloDateAndTimeFromClock() {
        LocalDate saoPauloToday = TODAY.minusDays(1);
        useCase = new GetDailyAvailabilityUseCase(
                sessionRepository,
                availabilityRepository,
                availabilityBlockRepository,
                occupancyRepository,
                Clock.fixed(Instant.parse("2024-06-10T02:30:00Z"), SAO_PAULO_ZONE)
        );
        givenAvailability(saoPauloToday, LocalTime.of(20, 0), LocalTime.of(21, 40));

        DailyAvailabilityResponse response = useCase.execute(SPECIALIST_ID, saoPauloToday);

        assertTrue(response.slots().isEmpty());
    }

    @Test
    void shouldMarkPendingReservationAsBooked() {
        LocalDate futureDate = TODAY.plusDays(1);
        givenAvailability(futureDate, LocalTime.of(8, 0), LocalTime.of(10, 0));
        ScheduleOccupancyEntity reservation = new ScheduleOccupancyEntity();
        reservation.setStatus("RESERVED");
        reservation.setStartAt(LocalDateTime.of(futureDate, LocalTime.of(8, 0)));
        reservation.setEndAt(LocalDateTime.of(futureDate, LocalTime.of(8, 50)));
        when(occupancyRepository.findActiveOverlapping(SPECIALIST_ID, futureDate.atStartOfDay(), futureDate.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(reservation));

        DailyAvailabilityResponse response = useCase.execute(SPECIALIST_ID, futureDate);

        assertTrue(response.slots().get(0).isBooked());
    }

    private void givenAvailability(LocalDate date, LocalTime startTime, LocalTime endTime) {
        Availability availability = Availability.create(SPECIALIST_ID, date.getDayOfWeek(), startTime, endTime);
        when(availabilityRepository.findBySpecialistIdAndDayOfWeek(SPECIALIST_ID, date.getDayOfWeek()))
                .thenReturn(List.of(availability));
        when(sessionRepository.findBySpecialistIdAndDate(SPECIALIST_ID, date)).thenReturn(List.of());
        when(occupancyRepository.findActiveOverlapping(SPECIALIST_ID, date.atStartOfDay(), date.plusDays(1).atStartOfDay())).thenReturn(List.of());
        when(availabilityBlockRepository.findAllBySpecialistId(SPECIALIST_ID)).thenReturn(List.of());
    }

    private List<LocalTime> starts(DailyAvailabilityResponse response) {
        return response.slots().stream().map(TimeSlot::start).toList();
    }
}
