package com.tuitionmanagement.app.dto.notification;

import com.tuitionmanagement.app.domain.entity.Notification;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        String eventId,
        String eventType,
        String title,
        String message,
        Long relatedSubmissionId,
        boolean read,
        Instant readAt,
        Instant createdAt
) {
    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getEventId(),
                n.getEventType(),
                n.getTitle(),
                n.getMessage(),
                n.getRelatedSubmissionId(),
                n.isRead(),
                n.getReadAt(),
                n.getCreatedAt()
        );
    }
}
