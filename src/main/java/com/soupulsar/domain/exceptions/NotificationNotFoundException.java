package com.soupulsar.domain.exceptions;

import java.util.UUID;

public class NotificationNotFoundException extends NotFoundException {
    public NotificationNotFoundException(UUID notificationId) {
        super("Notification not found with ID: " + notificationId);
    }
}
