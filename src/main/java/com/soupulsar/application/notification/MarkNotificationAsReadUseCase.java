package com.soupulsar.application.notification;

import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.exceptions.NotificationNotFoundException;
import com.soupulsar.domain.model.notification.Notification;
import com.soupulsar.domain.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

@RequiredArgsConstructor
public class MarkNotificationAsReadUseCase {

    private final SecurityUtils securityUtils;
    private final NotificationRepository notificationRepository;
    private final Clock clock;

    @Transactional
    public void execute(UUID notificationId) {
        UUID userId = securityUtils.getCurrentUserId();
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new NotificationNotFoundException(notificationId));

        notification.markAsRead(clock.instant());
        notificationRepository.save(notification);
    }
}
