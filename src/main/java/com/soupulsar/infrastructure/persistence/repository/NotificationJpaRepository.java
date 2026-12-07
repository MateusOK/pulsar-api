package com.soupulsar.infrastructure.persistence.repository;

import com.soupulsar.application.dto.response.NotificationResponse;
import com.soupulsar.infrastructure.persistence.entity.notification.NotificationEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface NotificationJpaRepository extends JpaRepository<NotificationEntity, UUID> {

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO notifications (
                id,
                user_id,
                type,
                title,
                message,
                session_id,
                dedup_key,
                read,
                created_at,
                read_at
            )
            VALUES (
                :id,
                :userId,
                :type,
                :title,
                :message,
                :sessionId,
                :dedupKey,
                FALSE,
                :createdAt,
                NULL
            )
            ON CONFLICT (user_id, dedup_key) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("type") String type,
            @Param("title") String title,
            @Param("message") String message,
            @Param("sessionId") UUID sessionId,
            @Param("dedupKey") String dedupKey,
            @Param("createdAt") Instant createdAt
    );

    Optional<NotificationEntity> findByIdAndUserId(UUID id, UUID userId);

    @Query(
            value = """
                    SELECT new com.soupulsar.application.dto.response.NotificationResponse(
                        n.id,
                        n.type,
                        n.title,
                        n.message,
                        n.sessionId,
                        s.specialistId,
                        n.read,
                        n.createdAt,
                        n.readAt
                    )
                    FROM NotificationEntity n
                    JOIN SessionEntity s ON s.sessionId = n.sessionId
                    WHERE n.userId = :userId
                    ORDER BY n.createdAt DESC, n.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(n)
                    FROM NotificationEntity n
                    WHERE n.userId = :userId
                    """
    )
    Page<NotificationResponse> findAllByUserId(@Param("userId") UUID userId, Pageable pageable);

    @Query(
            value = """
                    SELECT new com.soupulsar.application.dto.response.NotificationResponse(
                        n.id,
                        n.type,
                        n.title,
                        n.message,
                        n.sessionId,
                        s.specialistId,
                        n.read,
                        n.createdAt,
                        n.readAt
                    )
                    FROM NotificationEntity n
                    JOIN SessionEntity s ON s.sessionId = n.sessionId
                    WHERE n.userId = :userId
                    AND n.read = false
                    ORDER BY n.createdAt DESC, n.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(n)
                    FROM NotificationEntity n
                    WHERE n.userId = :userId
                    AND n.read = false
                    """
    )
    Page<NotificationResponse> findUnreadByUserId(@Param("userId") UUID userId, Pageable pageable);

    long countByUserIdAndReadFalse(UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE NotificationEntity n
            SET n.read = true, n.readAt = :readAt
            WHERE n.userId = :userId
            AND n.read = false
            """)
    int markAllAsReadByUserId(@Param("userId") UUID userId, @Param("readAt") Instant readAt);
}
