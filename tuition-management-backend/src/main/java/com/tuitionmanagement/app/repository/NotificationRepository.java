package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByRecipientId(Long recipientId, Pageable pageable);

    Page<Notification> findByRecipientIdAndReadFalse(Long recipientId, Pageable pageable);

    long countByRecipientIdAndReadFalse(Long recipientId);

    boolean existsByEventIdAndRecipientId(String eventId, Long recipientId);

    Optional<Notification> findByIdAndRecipientId(Long id, Long recipientId);

    @Modifying
    @Query("""
            update Notification n
            set n.read = true, n.readAt = :readAt
            where n.recipient.id = :recipientId
              and n.read = false
            """)
    int markAllReadForRecipient(@Param("recipientId") Long recipientId, @Param("readAt") Instant readAt);
}
