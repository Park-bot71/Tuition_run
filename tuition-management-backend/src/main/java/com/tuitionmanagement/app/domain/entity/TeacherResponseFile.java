package com.tuitionmanagement.app.domain.entity;

import com.tuitionmanagement.app.domain.enums.RoleName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "teacher_response_files")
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

    @NotBlank
    @Size(max = 2048)
    @Column(name = "file_url", nullable = false, length = 2048)
    private String fileUrl;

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
