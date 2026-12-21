package com.tuitionmanagement.app.dto.student;

import com.tuitionmanagement.app.domain.enums.ClassLevel;

import java.io.Serializable;

public record StudentDashboardSummaryResponse(
        Long studentId,
        ClassLevel classLevel,
        long totalSubmissions,
        long pendingSubmissions,
        long gradedSubmissions,
        long recentRemarksCount
) implements Serializable {
}
