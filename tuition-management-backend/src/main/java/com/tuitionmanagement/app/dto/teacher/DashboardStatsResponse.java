package com.tuitionmanagement.app.dto.teacher;

import java.io.Serializable;
import java.util.Map;

public record DashboardStatsResponse(
        long totalStudents,
        long classNineStudents,
        long classTenStudents,
        long totalSubmissions,
        long pendingCount,
        long reviewedCount,
        long gradedCount,
        long homeworkPending,
        long examPending,
        long punishmentPending,
        Map<String, ClassStatsResponse> byClass
) implements Serializable {
}
