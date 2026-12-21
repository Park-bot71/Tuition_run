package com.tuitionmanagement.app.domain.entity;

import com.tuitionmanagement.app.domain.enums.RoleName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@Table(
        name = "users",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_users_email", columnNames = "email")
        },
        indexes = {
                @Index(name = "idx_users_role_enabled_class", columnList = "role, is_enabled, school_class_id, full_name"),
                @Index(name = "idx_users_role_enabled_name", columnList = "role, is_enabled, full_name")
        }
)
public class User extends BaseEntity {

    @NotBlank
    @Size(max = 120)
    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @NotBlank
    @Email
    @Size(max = 180)
    @Column(name = "email", nullable = false, length = 180)
    private String email;

    @NotBlank
    @Size(max = 255)
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 30)
    private RoleName role;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "school_class_id")
    private SchoolClass schoolClass;

    @Size(max = 40)
    @Column(name = "roll_number", length = 40)
    private String rollNumber;

    @Size(max = 40)
    @Column(name = "guardian_phone", length = 40)
    private String guardianPhone;

    @Size(max = 120)
    @Column(name = "subject", length = 120)
    private String subject;

    @Column(name = "is_enabled", nullable = false)
    private boolean enabled = true;

    @OneToMany(mappedBy = "student")
    private List<Submission> submissions = new ArrayList<>();

    @OneToMany(mappedBy = "teacher")
    private List<Remark> remarks = new ArrayList<>();

    @OneToMany(mappedBy = "teacher")
    private List<TeacherResponseFile> responseFiles = new ArrayList<>();

    @AssertTrue(message = "Students must belong to exactly one school class")
    public boolean isStudentClassAssignmentValid() {
        return role != RoleName.STUDENT || schoolClass != null;
    }
}
