package com.tuitionmanagement.app.domain.entity;

import com.tuitionmanagement.app.domain.enums.MigrationJobStatus;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "storage_migration_jobs")
public class StorageMigrationJob extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "source_provider", nullable = false, length = 32)
    private StorageProviderType sourceProvider;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_provider", nullable = false, length = 32)
    private StorageProviderType targetProvider;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private MigrationJobStatus status = MigrationJobStatus.PENDING;

    @Column(name = "delete_source_after_verify", nullable = false)
    private boolean deleteSourceAfterVerify;

    @Column(name = "total_items", nullable = false)
    private int totalItems;

    @Column(name = "migrated_items", nullable = false)
    private int migratedItems;

    @Column(name = "failed_items", nullable = false)
    private int failedItems;

    @Column(name = "skipped_items", nullable = false)
    private int skippedItems;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "error_summary", length = 1000)
    private String errorSummary;
}
