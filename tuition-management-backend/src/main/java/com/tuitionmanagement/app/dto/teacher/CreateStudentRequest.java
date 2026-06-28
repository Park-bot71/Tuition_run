package com.tuitionmanagement.app.dto.teacher;

import com.tuitionmanagement.app.domain.enums.ClassLevel;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateStudentRequest(
        @NotBlank
        @Size(max = 120)
        String fullName,

        @NotBlank
        @Email
        @Size(max = 180)
        String email,

        @NotBlank
        @Size(min = 8, max = 72)
        String password,

        @NotNull
        ClassLevel classLevel,

        @Size(max = 40)
        String rollNumber,

        @Size(max = 40)
        String guardianPhone
) {
}
