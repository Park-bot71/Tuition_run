package com.tuitionmanagement.app.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(
        name = "cleanup_job_runs",
        indexes = {
                @Index(name = "idx_cleanup_runs_started_at", columnList = "started_at")
        }
)
public class CleanupJobRun extends BaseEntity {

    @Column(name = "instance_id", nullable = false, length = 120)
    private String instanceId;

    @Column(name = "trigger_mode", nullable = false, length = 32)
    private String triggerMode;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "eligible_count", nullable = false)
    private int eligibleCount;

    @Column(name = "expired_submissions_count", nullable = false)
    private int expiredSubmissionsCount;

    @Column(name = "deleted_files_count", nullable = false)
    private int deletedFilesCount;

    @Column(name = "failed_deletes_count", nullable = false)
    private int failedDeletesCount;

    @Column(name = "orphan_files_deleted_count", nullable = false)
    private int orphanFilesDeletedCount;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;
}
