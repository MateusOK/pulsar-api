package com.soupulsar.application.notification;

import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

@RequiredArgsConstructor
public class MarkAllNotificationsAsReadUseCase {

    private final SecurityUtils securityUtils;
    private final NotificationRepository notificationRepository;
    private final Clock clock;

    @Transactional
    public int execute() {
        UUID userId = securityUtils.getCurrentUserId();
        return notificationRepository.markAllAsReadByUserId(userId, clock.instant());
    }
}
