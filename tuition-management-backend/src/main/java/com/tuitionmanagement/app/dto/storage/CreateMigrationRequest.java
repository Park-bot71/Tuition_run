package com.tuitionmanagement.app.dto.storage;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import jakarta.validation.constraints.NotNull;

public record CreateMigrationRequest(
        @NotNull StorageProviderType sourceProvider,
        @NotNull StorageProviderType targetProvider,
        boolean deleteSourceAfterVerify
) {
}
