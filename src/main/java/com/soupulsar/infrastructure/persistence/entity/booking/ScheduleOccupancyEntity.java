package com.soupulsar.infrastructure.persistence.entity.booking;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "schedule_occupancies")
@Getter @Setter
public class ScheduleOccupancyEntity {
    @Id private UUID id;
    @Column(nullable = false) private UUID specialistId;
    @Column(nullable = false) private LocalDateTime startAt;
    @Column(nullable = false) private LocalDateTime endAt;
    @Column(nullable = false, length = 16) private String status;
    private UUID bookingAttemptId;
    private UUID sessionId;
}
