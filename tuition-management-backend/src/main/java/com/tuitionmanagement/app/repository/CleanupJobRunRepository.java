package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.CleanupJobRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CleanupJobRunRepository extends JpaRepository<CleanupJobRun, Long> {

    List<CleanupJobRun> findTop20ByOrderByStartedAtDesc();
}
