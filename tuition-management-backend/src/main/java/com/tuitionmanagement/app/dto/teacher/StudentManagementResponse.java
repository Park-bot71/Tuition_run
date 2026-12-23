package com.tuitionmanagement.app.dto.teacher;

import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.ClassLevel;

import java.io.Serializable;

public record StudentManagementResponse(
        Long id,
        String fullName,
        String email,
        ClassLevel classLevel,
        String rollNumber,
        String guardianPhone,
        boolean enabled,
        TodaySubmissionStatusResponse todaySubmissions
) implements Serializable {

    public static StudentManagementResponse from(User student, TodaySubmissionStatusResponse todaySubmissions) {
        ClassLevel classLevel = student.getSchoolClass() == null ? null : student.getSchoolClass().getClassLevel();

        return new StudentManagementResponse(
                student.getId(),
                student.getFullName(),
                student.getEmail(),
                classLevel,
                student.getRollNumber(),
                student.getGuardianPhone(),
                student.isEnabled(),
                todaySubmissions
        );
    }
}
