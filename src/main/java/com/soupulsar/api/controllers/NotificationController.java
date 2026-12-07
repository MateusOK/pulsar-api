package com.soupulsar.api.controllers;

import com.soupulsar.application.dto.response.NotificationResponse;
import com.soupulsar.application.dto.response.UnreadNotificationCountResponse;
import com.soupulsar.application.notification.CountUnreadNotificationsUseCase;
import com.soupulsar.application.notification.GetNotificationsUseCase;
import com.soupulsar.application.notification.MarkAllNotificationsAsReadUseCase;
import com.soupulsar.application.notification.MarkNotificationAsReadUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Endpoints for managing user notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final GetNotificationsUseCase getNotificationsUseCase;
    private final CountUnreadNotificationsUseCase countUnreadNotificationsUseCase;
    private final MarkNotificationAsReadUseCase markNotificationAsReadUseCase;
    private final MarkAllNotificationsAsReadUseCase markAllNotificationsAsReadUseCase;

    @Operation(summary = "List Notifications", description = "Retrieve paginated notifications for the authenticated user")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Notifications retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @GetMapping
    public ResponseEntity<Page<NotificationResponse>> getNotifications(
            @RequestParam(defaultValue = "0") Integer page,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(defaultValue = "false") boolean unreadOnly
    ) {
        return ResponseEntity.ok(getNotificationsUseCase.execute(page, size, unreadOnly));
    }

    @Operation(summary = "Count Unread Notifications", description = "Retrieve the count of unread notifications for the authenticated user")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Unread notification count retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @GetMapping("/unread/count")
    public ResponseEntity<UnreadNotificationCountResponse> countUnread() {
        return ResponseEntity.ok(countUnreadNotificationsUseCase.execute());
    }

    @Operation(summary = "Mark Notification as Read", description = "Mark a specific notification belonging to the authenticated user as read")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "Notification marked as read"),
            @ApiResponse(responseCode = "401", description = "Unauthorized"),
            @ApiResponse(responseCode = "404", description = "Notification not found")
    })
    @PatchMapping("/{notificationId}/read")
    public ResponseEntity<Void> markAsRead(@PathVariable UUID notificationId) {
        markNotificationAsReadUseCase.execute(notificationId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Mark All Notifications as Read", description = "Mark all unread notifications belonging to the authenticated user as read")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "204", description = "All notifications marked as read"),
            @ApiResponse(responseCode = "401", description = "Unauthorized")
    })
    @PatchMapping("/read-all")
    public ResponseEntity<Void> markAllAsRead() {
        markAllNotificationsAsReadUseCase.execute();
        return ResponseEntity.noContent().build();
    }
}
