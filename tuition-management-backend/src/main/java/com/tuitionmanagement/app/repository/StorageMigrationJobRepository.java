package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.StorageMigrationJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StorageMigrationJobRepository extends JpaRepository<StorageMigrationJob, Long> {

    List<StorageMigrationJob> findAllByOrderByCreatedAtDesc();
}
