package com.tuitionmanagement.app.domain.entity;

import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(
        name = "teacher_response_files",
        indexes = {
                @Index(name = "idx_response_files_submission", columnList = "submission_id"),
                @Index(name = "idx_response_files_teacher", columnList = "teacher_id"),
                @Index(name = "idx_response_files_storage_provider_file", columnList = "storage_provider, file_id")
        }
)
public class TeacherResponseFile extends BaseEntity {

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private Submission submission;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private User teacher;

    @NotBlank
    @Size(max = 255)
    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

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

    @Size(max = 120)
    @Column(name = "content_type", length = 120)
    private String contentType;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @AssertTrue(message = "Teacher response files must be uploaded by a teacher")
    public boolean isUploadedByTeacher() {
        return teacher == null || teacher.getRole() == RoleName.TEACHER;
    }
}
