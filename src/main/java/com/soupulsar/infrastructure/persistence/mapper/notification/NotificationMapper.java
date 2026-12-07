package com.soupulsar.infrastructure.persistence.mapper.notification;

import com.soupulsar.domain.model.notification.Notification;
import com.soupulsar.infrastructure.persistence.entity.notification.NotificationEntity;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class NotificationMapper {

    public static NotificationEntity toEntity(Notification notification) {
        if (notification == null) {
            return null;
        }
        return NotificationEntity.builder()
                .id(notification.getId())
                .userId(notification.getUserId())
                .type(notification.getType())
                .title(notification.getTitle())
                .message(notification.getMessage())
                .sessionId(notification.getSessionId())
                .dedupKey(notification.getDedupKey())
                .read(notification.isRead())
                .createdAt(notification.getCreatedAt())
                .readAt(notification.getReadAt())
                .build();
    }

    public static Notification toModel(NotificationEntity entity) {
        if (entity == null) {
            return null;
        }
        return Notification.restore(
                entity.getId(),
                entity.getUserId(),
                entity.getType(),
                entity.getTitle(),
                entity.getMessage(),
                entity.getSessionId(),
                entity.getDedupKey(),
                entity.isRead(),
                entity.getCreatedAt(),
                entity.getReadAt()
        );
    }
}
