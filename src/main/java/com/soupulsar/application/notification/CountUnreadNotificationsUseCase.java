package com.soupulsar.application.notification;

import com.soupulsar.application.dto.response.UnreadNotificationCountResponse;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@RequiredArgsConstructor
public class CountUnreadNotificationsUseCase {

    private final SecurityUtils securityUtils;
    private final NotificationRepository notificationRepository;

    @Transactional(readOnly = true)
    public UnreadNotificationCountResponse execute() {
        UUID userId = securityUtils.getCurrentUserId();
        long unreadCount = notificationRepository.countUnreadByUserId(userId);
        return new UnreadNotificationCountResponse(unreadCount);
    }
}
