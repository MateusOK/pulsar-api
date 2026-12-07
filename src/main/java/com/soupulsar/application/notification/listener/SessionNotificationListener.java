package com.soupulsar.application.notification.listener;

import com.soupulsar.domain.event.SessionCancelledEvent;
import com.soupulsar.domain.event.SessionCompletedEvent;
import com.soupulsar.domain.event.SessionCompletionRequestedEvent;
import com.soupulsar.domain.event.SessionConfirmedEvent;
import com.soupulsar.domain.event.SessionRescheduledEvent;
import com.soupulsar.domain.model.enums.NotificationType;
import com.soupulsar.domain.model.enums.SessionCancelledBy;
import com.soupulsar.domain.model.notification.Notification;
import com.soupulsar.domain.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class SessionNotificationListener {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    @EventListener
    public void onSessionConfirmed(SessionConfirmedEvent event) {
        UUID recipientId = event.specialistId();
        String dedupKey = "SESSION_SCHEDULED:" + event.sessionId() + ":" + recipientId;
        saveNotification(
                recipientId,
                NotificationType.SESSION_SCHEDULED,
                "Nova sessão confirmada",
                "Uma nova sessão foi confirmada para " + formatDateTime(event.startAt()) + ".",
                event.sessionId(),
                dedupKey
        );
    }

    @EventListener
    public void onSessionRescheduled(SessionRescheduledEvent event) {
        UUID recipientId = event.clientId();
        String dedupKey = "SESSION_RESCHEDULED:" + event.sessionId() + ":" + recipientId + ":" + event.newStartAt();
        saveNotification(
                recipientId,
                NotificationType.SESSION_RESCHEDULED,
                "Sessão remarcada",
                "Sua sessão foi remarcada para " + formatDateTime(event.newStartAt()) + ".",
                event.sessionId(),
                dedupKey
        );
    }

    @EventListener
    public void onSessionCancelled(SessionCancelledEvent event) {
        if (event.cancelledBy() == SessionCancelledBy.SPECIALIST) {
            UUID recipientId = event.clientId();
            String dedupKey = "SESSION_CANCELLED_BY_SPECIALIST:" + event.sessionId() + ":" + recipientId;
            saveNotification(
                    recipientId,
                    NotificationType.SESSION_CANCELLED_BY_SPECIALIST,
                    "Sessão cancelada pelo especialista",
                    "A sessão agendada para " + formatDateTime(event.startAt()) + " foi cancelada pelo especialista.",
                    event.sessionId(),
                    dedupKey
            );
            return;
        }

        UUID recipientId = event.specialistId();
        String dedupKey = "SESSION_CANCELLED_BY_CLIENT:" + event.sessionId() + ":" + recipientId;
        saveNotification(
                recipientId,
                NotificationType.SESSION_CANCELLED_BY_CLIENT,
                "Sessão cancelada pelo cliente",
                "A sessão agendada para " + formatDateTime(event.startAt()) + " foi cancelada pelo cliente.",
                event.sessionId(),
                dedupKey
        );
    }

    @EventListener
    public void onSessionCompletionRequested(SessionCompletionRequestedEvent event) {
        UUID recipientId = event.specialistId();
        String dedupKey = "SESSION_COMPLETION_REQUESTED:" + event.sessionId() + ":" + recipientId;
        saveNotification(
                recipientId,
                NotificationType.SESSION_COMPLETION_REQUESTED,
                "Confirme a conclusão da sessão",
                "A sessão de " + formatDateTime(event.startAt()) + " já foi encerrada. Informe o resultado do atendimento.",
                event.sessionId(),
                dedupKey
        );
    }

    @EventListener
    public void onSessionCompleted(SessionCompletedEvent event) {
        UUID recipientId = event.clientId();
        String dedupKey = "SESSION_REVIEW_REQUESTED:" + event.sessionId() + ":" + recipientId;
        saveNotification(
                recipientId,
                NotificationType.SESSION_REVIEW_REQUESTED,
                "Avalie sua sessão",
                "Sua sessão foi concluída. Conte como foi sua experiência avaliando o especialista.",
                event.sessionId(),
                dedupKey
        );
    }

    private void saveNotification(
            UUID userId,
            NotificationType type,
            String title,
            String message,
            UUID sessionId,
            String dedupKey
    ) {
        Notification notification = Notification.create(
                userId,
                type,
                title,
                message,
                sessionId,
                dedupKey,
                clock.instant()
        );
        notificationRepository.saveIfAbsent(notification);
    }

    private String formatDateTime(LocalDateTime dateTime) {
        return dateTime.format(DATE_TIME_FORMATTER);
    }
}
