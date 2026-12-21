package com.tuitionmanagement.app.dto.teacher;

import com.tuitionmanagement.app.domain.enums.ClassLevel;

import java.io.Serializable;

public record ClassStatsResponse(
        ClassLevel classLevel,
        long activeStudents,
        long totalSubmissions,
        long pendingSubmissions,
        long reviewedSubmissions,
        long gradedSubmissions,
        long homeworkPending,
        long examPending,
        long punishmentPending
) implements Serializable {
}
