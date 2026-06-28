package com.tuitionmanagement.app.domain.entity;

import com.tuitionmanagement.app.domain.enums.ClassLevel;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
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
        name = "school_classes",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_school_classes_class_level", columnNames = "class_level")
        }
)
public class SchoolClass extends BaseEntity {

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "class_level", nullable = false, length = 20)
    private ClassLevel classLevel;

    @NotBlank
    @Size(max = 80)
    @Column(name = "display_name", nullable = false, length = 80)
    private String displayName;

    @OneToMany(mappedBy = "schoolClass")
    private List<User> students = new ArrayList<>();

    @OneToMany(mappedBy = "schoolClass", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Submission> submissions = new ArrayList<>();
}
