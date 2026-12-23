package com.tuitionmanagement.app.repository;

import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    List<Submission> findByStudentId(Long studentId);

    @EntityGraph(attributePaths = {"schoolClass"})
    List<Submission> findByStudentIdAndDeletedAtIsNullOrderBySubmittedAtDesc(Long studentId);

    @EntityGraph(attributePaths = {"schoolClass"})
    Page<Submission> findByStudentIdAndDeletedAtIsNull(Long studentId, Pageable pageable);

    @EntityGraph(attributePaths = {"student", "schoolClass"})
    @Query("""
            select s
            from Submission s
            where (:classLevel is null or s.schoolClass.classLevel = :classLevel)
              and (:type is null or s.type = :type)
              and s.deletedAt is null
            order by s.submittedAt desc
            """)
    List<Submission> findForTeacherReview(
            @Param("classLevel") ClassLevel classLevel,
            @Param("type") SubmissionType type
    );

    @EntityGraph(attributePaths = {"student", "schoolClass"})
    @Query(
            value = """
                    select s
                    from Submission s
                    where (:classLevel is null or s.schoolClass.classLevel = :classLevel)
                      and (:type is null or s.type = :type)
                      and (:status is null or s.status = :status)
                      and s.deletedAt is null
                    """,
            countQuery = """
                    select count(s)
                    from Submission s
                    where (:classLevel is null or s.schoolClass.classLevel = :classLevel)
                      and (:type is null or s.type = :type)
                      and (:status is null or s.status = :status)
                      and s.deletedAt is null
                    """
    )
    Page<Submission> findForTeacherReviewPaged(
            @Param("classLevel") ClassLevel classLevel,
            @Param("type") SubmissionType type,
            @Param("status") SubmissionStatus status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"student", "schoolClass"})
    @Query("""
            select s
            from Submission s
            where s.id = :id
              and s.deletedAt is null
            """)
    Optional<Submission> findActiveWithStudentAndSchoolClassById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"student", "schoolClass"})
    List<Submission> findByStudentIdAndDeletedAtIsNullAndGradeIsNotNullOrderByReviewedAtDescSubmittedAtDesc(Long studentId);

    List<Submission> findBySchoolClassId(Long schoolClassId);

    List<Submission> findByType(SubmissionType type);

    List<Submission> findByStatus(SubmissionStatus status);

    @Query("""
            select distinct s.student.id as studentId, s.type as type
            from Submission s
            where s.student.id in :studentIds
              and s.submittedAt >= :startInclusive
              and s.submittedAt < :endExclusive
              and s.deletedAt is null
            """)
    List<StudentSubmissionTypeView> findSubmittedTypesForStudentsBetween(
            @Param("studentIds") List<Long> studentIds,
            @Param("startInclusive") Instant startInclusive,
            @Param("endExclusive") Instant endExclusive
    );

    @Query("""
            select s.schoolClass.classLevel as classLevel,
                   s.type as type,
                   s.status as status,
                   count(s) as total
            from Submission s
            where s.deletedAt is null
            group by s.schoolClass.classLevel, s.type, s.status
            """)
    List<SubmissionStatusCountView> aggregateStatusCounts();

    @Query("""
            select s.schoolClass.classLevel as classLevel,
                   s.type as type,
                   s.status as status,
                   count(s) as total
            from Submission s
            where s.deletedAt is null
              and s.schoolClass.classLevel = :classLevel
            group by s.schoolClass.classLevel, s.type, s.status
            """)
    List<SubmissionStatusCountView> aggregateStatusCountsByClass(@Param("classLevel") ClassLevel classLevel);

    long countByStudentIdAndDeletedAtIsNull(Long studentId);

    long countByStudentIdAndDeletedAtIsNullAndStatus(Long studentId, SubmissionStatus status);

    long countByStudentIdAndDeletedAtIsNullAndGradeIsNotNull(Long studentId);

    @Query("""
            select s
            from Submission s
            where s.deletedAt is null
              and s.fileDeletedAt is null
              and (
                  (s.reviewedAt is not null and s.reviewedAt <= :cutoff)
                  or (s.usedAt is not null and s.usedAt <= :cutoff)
              )
            order by s.reviewedAt asc, s.usedAt asc, s.id asc
            """)
    List<Submission> findOldReviewedOrUsedSubmissions(@Param("cutoff") Instant cutoff);

    @Query("""
            select s
            from Submission s
            where s.deletedAt is null
              and s.fileDeletedAt is null
              and s.fileId is not null
              and s.storageProvider = :provider
            """)
    List<Submission> findActiveByStorageProvider(@Param("provider") StorageProviderType provider);

    @Query("""
            select s.fileId
            from Submission s
            where s.deletedAt is null
              and s.fileDeletedAt is null
              and s.fileId is not null
              and s.storageProvider = :provider
            """)
    List<String> findActiveFileIdsByStorageProvider(@Param("provider") StorageProviderType provider);

    @Modifying
    @Query("""
            update Submission s
            set s.fileDeletedAt = :deletedAt,
                s.fileUrl = null,
                s.fileId = null
            where s.id = :submissionId
              and s.fileDeletedAt is null
            """)
    int expireFileById(
            @Param("submissionId") Long submissionId,
            @Param("deletedAt") Instant deletedAt
    );

    @Modifying
    @Query("""
            update Submission s
            set s.deletedAt = :deletedAt
            where s.id = :submissionId
            """)
    int softDeleteById(
            @Param("submissionId") Long submissionId,
            @Param("deletedAt") Instant deletedAt
    );
}
