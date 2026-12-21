package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.dto.common.PageResponse;
import com.tuitionmanagement.app.dto.notification.NotificationResponse;
import com.tuitionmanagement.app.security.AppUserDetails;
import com.tuitionmanagement.app.service.NotificationService;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Validated
@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("hasAnyRole('TEACHER', 'STUDENT')")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public PageResponse<NotificationResponse> listNotifications(
            @AuthenticationPrincipal AppUserDetails userDetails,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return notificationService.listNotifications(userDetails.getId(), unreadOnly, page, size);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> getUnreadCount(@AuthenticationPrincipal AppUserDetails userDetails) {
        return Map.of("unreadCount", notificationService.countUnread(userDetails.getId()));
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(
            @AuthenticationPrincipal AppUserDetails userDetails,
            @PathVariable @Min(1) Long notificationId
    ) {
        return notificationService.markRead(userDetails.getId(), notificationId);
    }

    @PatchMapping("/read-all")
    public Map<String, Integer> markAllRead(@AuthenticationPrincipal AppUserDetails userDetails) {
        return Map.of("updatedCount", notificationService.markAllRead(userDetails.getId()));
    }
}
