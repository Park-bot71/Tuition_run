package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TeacherResponseFileRepository extends JpaRepository<TeacherResponseFile, Long> {

    @EntityGraph(attributePaths = {"teacher"})
    List<TeacherResponseFile> findBySubmissionId(Long submissionId);

    @Query("""
            select f
            from TeacherResponseFile f
            join fetch f.submission s
            join fetch s.student
            where f.id = :id
            """)
    Optional<TeacherResponseFile> findWithSubmissionAndStudentById(@Param("id") Long id);

    List<TeacherResponseFile> findByTeacherId(Long teacherId);

    @Query("""
            select f
            from TeacherResponseFile f
            join fetch f.teacher
            join fetch f.submission s
            where s.id in :submissionIds
            order by f.createdAt asc
            """)
    List<TeacherResponseFile> findBySubmissionIdInWithTeacher(@Param("submissionIds") Collection<Long> submissionIds);

    @Query("""
            select f
            from TeacherResponseFile f
            where f.fileDeletedAt is null
              and f.fileId is not null
              and f.storageProvider = :provider
            """)
    List<TeacherResponseFile> findActiveByStorageProvider(
            @Param("provider") com.tuitionmanagement.app.domain.enums.StorageProviderType provider
    );

    @Query("""
            select f.fileId
            from TeacherResponseFile f
            where f.fileDeletedAt is null
              and f.fileId is not null
              and f.storageProvider = :provider
            """)
    List<String> findActiveFileIdsByStorageProvider(
            @Param("provider") com.tuitionmanagement.app.domain.enums.StorageProviderType provider
    );

    @Modifying
    @Query("""
            update TeacherResponseFile f
            set f.fileDeletedAt = :deletedAt,
                f.fileUrl = null,
                f.fileId = null
            where f.submission.id = :submissionId
              and f.fileDeletedAt is null
            """)
    int expireFilesBySubmissionId(
            @Param("submissionId") Long submissionId,
            @Param("deletedAt") Instant deletedAt
    );

    @Modifying
    @Query("delete from TeacherResponseFile f where f.submission.id = :submissionId")
    int deleteBySubmissionIdForRetention(@Param("submissionId") Long submissionId);
}
