package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.OutboxEvent;
import com.tuitionmanagement.app.domain.enums.OutboxStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    @Query("""
            select o
            from OutboxEvent o
            where o.status = :status
              and o.nextAttemptAt <= :now
            order by o.id asc
            """)
    List<OutboxEvent> findReadyForPublish(
            @Param("status") OutboxStatus status,
            @Param("now") Instant now,
            Pageable pageable
    );

    long countByStatus(OutboxStatus status);
}
