package com.soupulsar.domain.repository;

import com.soupulsar.application.dto.response.NotificationResponse;
import com.soupulsar.domain.model.notification.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository {

    boolean saveIfAbsent(Notification notification);

    Notification save(Notification notification);

    Optional<Notification> findByIdAndUserId(UUID notificationId, UUID userId);

    Page<NotificationResponse> findByUserId(UUID userId, boolean unreadOnly, Pageable pageable);

    long countUnreadByUserId(UUID userId);

    int markAllAsReadByUserId(UUID userId, Instant readAt);
}
