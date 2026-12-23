package com.tuitionmanagement.app.domain.entity;

import com.tuitionmanagement.app.domain.enums.MigrationItemStatus;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(
        name = "storage_migration_items",
        indexes = {
                @Index(name = "idx_migration_items_job_status", columnList = "job_id, status")
        }
)
public class StorageMigrationItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private StorageMigrationJob job;

    @Column(name = "entity_type", nullable = false, length = 40)
    private String entityType;

    @Column(name = "entity_id", nullable = false)
    private Long entityId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_provider", nullable = false, length = 32)
    private StorageProviderType sourceProvider;

    @Column(name = "source_file_id", nullable = false, length = 255)
    private String sourceFileId;

    @Column(name = "source_file_url", length = 2048)
    private String sourceFileUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_provider", nullable = false, length = 32)
    private StorageProviderType targetProvider;

    @Column(name = "target_file_id", length = 255)
    private String targetFileId;

    @Column(name = "target_file_url", length = 2048)
    private String targetFileUrl;

    @Column(name = "checksum_sha256", length = 64)
    private String checksumSha256;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Column(name = "verified", nullable = false)
    private boolean verified;

    @Column(name = "source_deleted", nullable = false)
    private boolean sourceDeleted;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private MigrationItemStatus status = MigrationItemStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "last_error", length = 1000)
    private String lastError;
}
