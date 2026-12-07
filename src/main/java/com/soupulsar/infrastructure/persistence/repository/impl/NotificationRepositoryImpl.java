package com.soupulsar.infrastructure.persistence.repository.impl;

import com.soupulsar.application.dto.response.NotificationResponse;
import com.soupulsar.domain.model.notification.Notification;
import com.soupulsar.domain.repository.NotificationRepository;
import com.soupulsar.infrastructure.persistence.entity.notification.NotificationEntity;
import com.soupulsar.infrastructure.persistence.mapper.notification.NotificationMapper;
import com.soupulsar.infrastructure.persistence.repository.NotificationJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class NotificationRepositoryImpl implements NotificationRepository {

    private final NotificationJpaRepository jpaRepository;

    @Override
    public boolean saveIfAbsent(Notification notification) {
        int rowsAffected = jpaRepository.insertIfAbsent(
                notification.getId(),
                notification.getUserId(),
                notification.getType().name(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getSessionId(),
                notification.getDedupKey(),
                notification.getCreatedAt()
        );
        return rowsAffected > 0;
    }

    @Override
    public Notification save(Notification notification) {
        NotificationEntity entity = NotificationMapper.toEntity(notification);
        NotificationEntity saved = jpaRepository.save(entity);
        return NotificationMapper.toModel(saved);
    }

    @Override
    public Optional<Notification> findByIdAndUserId(UUID notificationId, UUID userId) {
        return jpaRepository.findByIdAndUserId(notificationId, userId)
                .map(NotificationMapper::toModel);
    }

    @Override
    public Page<NotificationResponse> findByUserId(UUID userId, boolean unreadOnly, Pageable pageable) {
        if (unreadOnly) {
            return jpaRepository.findUnreadByUserId(userId, pageable);
        }
        return jpaRepository.findAllByUserId(userId, pageable);
    }

    @Override
    public long countUnreadByUserId(UUID userId) {
        return jpaRepository.countByUserIdAndReadFalse(userId);
    }

    @Override
    public int markAllAsReadByUserId(UUID userId, Instant readAt) {
        return jpaRepository.markAllAsReadByUserId(userId, readAt);
    }
}
