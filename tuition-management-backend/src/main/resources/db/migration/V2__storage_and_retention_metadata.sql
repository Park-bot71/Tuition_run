ALTER TABLE submissions
    ADD COLUMN storage_provider VARCHAR(32) NOT NULL DEFAULT 'CLOUDINARY';

ALTER TABLE submissions
    ADD COLUMN file_deleted_at TIMESTAMP(6) NULL;

ALTER TABLE submissions
    ADD COLUMN file_checksum VARCHAR(64) NULL;

ALTER TABLE submissions
    MODIFY COLUMN file_url VARCHAR(2048) NULL;

CREATE INDEX idx_submissions_retention ON submissions (file_deleted_at, deleted_at, reviewed_at, used_at);
CREATE INDEX idx_submissions_storage_provider_file ON submissions (storage_provider, file_id);

ALTER TABLE teacher_response_files
    ADD COLUMN storage_provider VARCHAR(32) NOT NULL DEFAULT 'CLOUDINARY';

ALTER TABLE teacher_response_files
    ADD COLUMN file_deleted_at TIMESTAMP(6) NULL;

ALTER TABLE teacher_response_files
    ADD COLUMN file_checksum VARCHAR(64) NULL;

ALTER TABLE teacher_response_files
    MODIFY COLUMN file_url VARCHAR(2048) NULL;

CREATE INDEX idx_response_files_storage_provider_file ON teacher_response_files (storage_provider, file_id);

CREATE TABLE storage_migration_jobs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    source_provider VARCHAR(32) NOT NULL,
    target_provider VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    delete_source_after_verify BOOLEAN NOT NULL DEFAULT FALSE,
    total_items INT NOT NULL DEFAULT 0,
    migrated_items INT NOT NULL DEFAULT 0,
    failed_items INT NOT NULL DEFAULT 0,
    skipped_items INT NOT NULL DEFAULT 0,
    started_at TIMESTAMP(6) NULL,
    completed_at TIMESTAMP(6) NULL,
    error_summary VARCHAR(1000) NULL,
    PRIMARY KEY (id)
);

CREATE TABLE storage_migration_items (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    job_id BIGINT NOT NULL,
    entity_type VARCHAR(40) NOT NULL,
    entity_id BIGINT NOT NULL,
    source_provider VARCHAR(32) NOT NULL,
    source_file_id VARCHAR(255) NOT NULL,
    source_file_url VARCHAR(2048) NULL,
    target_provider VARCHAR(32) NOT NULL,
    target_file_id VARCHAR(255) NULL,
    target_file_url VARCHAR(2048) NULL,
    checksum_sha256 VARCHAR(64) NULL,
    file_size_bytes BIGINT NULL,
    verified BOOLEAN NOT NULL DEFAULT FALSE,
    source_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(32) NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    last_error VARCHAR(1000) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_migration_items_job FOREIGN KEY (job_id) REFERENCES storage_migration_jobs (id)
);

CREATE INDEX idx_migration_items_job_status ON storage_migration_items (job_id, status);

CREATE TABLE distributed_locks (
    lock_name VARCHAR(100) NOT NULL,
    locked_by VARCHAR(120) NOT NULL,
    locked_until TIMESTAMP(6) NOT NULL,
    acquired_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (lock_name)
);

CREATE TABLE cleanup_job_runs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    instance_id VARCHAR(120) NOT NULL,
    trigger_mode VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    eligible_count INT NOT NULL DEFAULT 0,
    expired_submissions_count INT NOT NULL DEFAULT 0,
    deleted_files_count INT NOT NULL DEFAULT 0,
    failed_deletes_count INT NOT NULL DEFAULT 0,
    orphan_files_deleted_count INT NOT NULL DEFAULT 0,
    started_at TIMESTAMP(6) NOT NULL,
    completed_at TIMESTAMP(6) NULL,
    error_message VARCHAR(1000) NULL,
    PRIMARY KEY (id)
);

CREATE INDEX idx_cleanup_runs_started_at ON cleanup_job_runs (started_at);
