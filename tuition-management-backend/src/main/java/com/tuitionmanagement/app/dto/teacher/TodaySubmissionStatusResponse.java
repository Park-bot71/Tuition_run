package com.tuitionmanagement.app.dto.teacher;

import java.io.Serializable;

public record TodaySubmissionStatusResponse(
        boolean homeworkSubmitted,
        boolean examSubmitted,
        boolean punishmentSubmitted
) implements Serializable {
}
