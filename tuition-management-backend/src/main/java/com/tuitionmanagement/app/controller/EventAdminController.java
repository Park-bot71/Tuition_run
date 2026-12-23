package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.domain.entity.AuditLog;
import com.tuitionmanagement.app.domain.enums.OutboxStatus;
import com.tuitionmanagement.app.dto.common.PageResponse;
import com.tuitionmanagement.app.repository.AuditLogRepository;
import com.tuitionmanagement.app.repository.NotificationRepository;
import com.tuitionmanagement.app.repository.OutboxEventRepository;
import com.tuitionmanagement.app.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/events")
@PreAuthorize("hasRole('TEACHER')")
@RequiredArgsConstructor
public class EventAdminController {

    private final OutboxEventRepository outboxEventRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final AuditLogRepository auditLogRepository;
    private final NotificationRepository notificationRepository;

    @GetMapping("/stats")
    public Map<String, Object> getEventStats() {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("outboxPending", outboxEventRepository.countByStatus(OutboxStatus.PENDING));
        stats.put("outboxPublished", outboxEventRepository.countByStatus(OutboxStatus.PUBLISHED));
        stats.put("outboxFailed", outboxEventRepository.countByStatus(OutboxStatus.FAILED));
        stats.put("processedEvents", processedEventRepository.countByStatus("PROCESSED"));
        stats.put("deadLetteredEvents", processedEventRepository.countByStatus("DEAD_LETTERED"));
        stats.put("auditLogsCount", auditLogRepository.count());
        stats.put("notificationsCount", notificationRepository.count());
        return stats;
    }

    @GetMapping("/audit")
    public PageResponse<AuditLogView> listAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Page<AuditLog> result = auditLogRepository.findAllByOrderByOccurredAtDesc(PageRequest.of(safePage, safeSize));
        return PageResponse.from(result, AuditLogView::from);
    }

    public record AuditLogView(
            Long id,
            String eventId,
            String eventType,
            String aggregateType,
            String aggregateId,
            Long actorUserId,
            String summary,
            Instant occurredAt,
            Instant recordedAt
    ) {
        static AuditLogView from(AuditLog log) {
            return new AuditLogView(
                    log.getId(),
                    log.getEventId(),
                    log.getEventType(),
                    log.getAggregateType(),
                    log.getAggregateId(),
                    log.getActorUserId(),
                    log.getSummary(),
                    log.getOccurredAt(),
                    log.getRecordedAt()
            );
        }
    }
}
