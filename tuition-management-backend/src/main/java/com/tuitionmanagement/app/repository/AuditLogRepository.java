package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    boolean existsByEventId(String eventId);

    Page<AuditLog> findAllByOrderByOccurredAtDesc(Pageable pageable);
}
