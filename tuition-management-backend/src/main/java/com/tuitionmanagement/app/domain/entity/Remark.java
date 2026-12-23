package com.tuitionmanagement.app.domain.entity;

import com.tuitionmanagement.app.domain.enums.RoleName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

@Getter
@Setter
@Entity
@Table(
        name = "remarks",
        indexes = {
                @Index(name = "idx_remarks_submission_created", columnList = "submission_id, created_at"),
                @Index(name = "idx_remarks_teacher", columnList = "teacher_id")
        }
)
public class Remark extends BaseEntity {

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false)
    private Submission submission;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private User teacher;

    @NotBlank
    @Size(max = 1000)
    @Column(name = "message", nullable = false, length = 1000)
    private String message;

    @AssertTrue(message = "Remarks must be written by a teacher")
    public boolean isWrittenByTeacher() {
        return teacher == null || teacher.getRole() == RoleName.TEACHER;
    }
}
