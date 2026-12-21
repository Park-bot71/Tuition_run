package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.StorageMigrationItem;
import com.tuitionmanagement.app.domain.enums.MigrationItemStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StorageMigrationItemRepository extends JpaRepository<StorageMigrationItem, Long> {

    List<StorageMigrationItem> findByJobIdOrderByIdAsc(Long jobId);

    List<StorageMigrationItem> findByJobIdAndStatusOrderByIdAsc(Long jobId, MigrationItemStatus status);
}
