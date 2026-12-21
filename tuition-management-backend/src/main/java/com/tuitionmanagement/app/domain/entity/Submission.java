package com.tuitionmanagement.app.domain.entity;

import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@Table(
        name = "submissions",
        indexes = {
                @Index(name = "idx_submissions_deleted_class_type_submitted", columnList = "deleted_at, school_class_id, submission_type, submitted_at"),
                @Index(name = "idx_submissions_student_deleted_submitted", columnList = "student_id, deleted_at, submitted_at"),
                @Index(name = "idx_submissions_student_grade_reviewed", columnList = "student_id, deleted_at, grade, reviewed_at"),
                @Index(name = "idx_submissions_status_type", columnList = "deleted_at, status, submission_type"),
                @Index(name = "idx_submissions_retention", columnList = "file_deleted_at, deleted_at, reviewed_at, used_at"),
                @Index(name = "idx_submissions_storage_provider_file", columnList = "storage_provider, file_id")
        }
)
public class Submission extends BaseEntity {

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "school_class_id", nullable = false)
    private SchoolClass schoolClass;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "submission_type", nullable = false, length = 30)
    private SubmissionType type;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private SubmissionStatus status = SubmissionStatus.SUBMITTED;

    @NotBlank
    @Size(max = 180)
    @Column(name = "title", nullable = false, length = 180)
    private String title;

    @Size(max = 2048)
    @Column(name = "file_url", length = 2048)
    private String fileUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_provider", nullable = false, length = 32)
    private StorageProviderType storageProvider = StorageProviderType.CLOUDINARY;

    @Size(max = 64)
    @Column(name = "file_checksum", length = 64)
    private String fileChecksum;

    @Column(name = "file_deleted_at")
    private Instant fileDeletedAt;

    @Size(max = 255)
    @Column(name = "file_id")
    private String fileId;

    @Size(max = 255)
    @Column(name = "original_filename")
    private String originalFilename;

    @Size(max = 120)
    @Column(name = "content_type", length = 120)
    private String contentType;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Size(max = 20)
    @Column(name = "grade", length = 20)
    private String grade;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @OneToMany(mappedBy = "submission", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Remark> remarks = new ArrayList<>();

    @OneToMany(mappedBy = "submission", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<TeacherResponseFile> teacherResponseFiles = new ArrayList<>();

    @PrePersist
    void prePersist() {
        if (submittedAt == null) {
            submittedAt = Instant.now();
        }
    }

    @AssertTrue(message = "Submission student must have STUDENT role")
    public boolean isSubmittedByStudent() {
        return student == null || student.getRole() == RoleName.STUDENT;
    }
}
