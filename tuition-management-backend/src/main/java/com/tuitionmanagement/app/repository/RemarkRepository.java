package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.Remark;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface RemarkRepository extends JpaRepository<Remark, Long> {

    List<Remark> findBySubmissionId(Long submissionId);

    List<Remark> findByTeacherId(Long teacherId);

    @EntityGraph(attributePaths = {"submission", "teacher"})
    List<Remark> findBySubmissionStudentIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
            Long studentId,
            Instant createdAt
    );

    @Modifying
    @Query("delete from Remark r where r.submission.id = :submissionId")
    int deleteBySubmissionIdForRetention(@Param("submissionId") Long submissionId);
}
