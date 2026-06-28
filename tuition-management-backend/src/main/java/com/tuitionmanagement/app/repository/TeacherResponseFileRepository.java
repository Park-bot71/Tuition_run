package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TeacherResponseFileRepository extends JpaRepository<TeacherResponseFile, Long> {

    List<TeacherResponseFile> findBySubmissionId(Long submissionId);

    List<TeacherResponseFile> findByTeacherId(Long teacherId);

    @Modifying
    @Query("delete from TeacherResponseFile f where f.submission.id = :submissionId")
    int deleteBySubmissionIdForRetention(@Param("submissionId") Long submissionId);
}
