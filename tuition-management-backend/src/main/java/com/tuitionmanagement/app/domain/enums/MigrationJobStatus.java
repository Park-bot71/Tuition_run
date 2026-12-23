package com.tuitionmanagement.app.domain.enums;

public enum MigrationJobStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    COMPLETED_WITH_ERRORS,
    ROLLED_BACK,
    FAILED
}
