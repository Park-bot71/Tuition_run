package com.tuitionmanagement.app.dto.teacher;

public record TodaySubmissionStatusResponse(
        boolean homeworkSubmitted,
        boolean examSubmitted,
        boolean punishmentSubmitted
) {
}
