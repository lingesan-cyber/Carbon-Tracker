package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.NotificationPageResponse;
import com.carbon.carbondet.dto.NotificationResponse;
import com.carbon.carbondet.service.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/org/notifications")
public class OrganizationNotificationController {

    private final NotificationService notificationService;

    public OrganizationNotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public NotificationPageResponse list(
            Authentication auth,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return notificationService.getOrganizationNotifications(auth.getName(), unreadOnly, page, size);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(Authentication auth) {
        return Map.of("unreadCount", notificationService.getOrganizationUnreadCount(auth.getName()));
    }

    @PatchMapping("/{id}/read")
    public NotificationResponse markRead(Authentication auth, @PathVariable Long id) {
        return notificationService.markOrganizationNotificationRead(auth.getName(), id);
    }

    @PatchMapping("/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markAllRead(Authentication auth) {
        notificationService.markAllOrganizationNotificationsRead(auth.getName());
    }
}
