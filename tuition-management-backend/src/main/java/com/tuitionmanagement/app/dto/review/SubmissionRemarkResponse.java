package com.tuitionmanagement.app.dto.review;

import com.tuitionmanagement.app.domain.entity.Remark;

import java.time.Instant;

public record SubmissionRemarkResponse(
        Long id,
        Long submissionId,
        String submissionTitle,
        String message,
        String teacherName,
        Instant createdAt
) {

    public static SubmissionRemarkResponse from(Remark remark) {
        return new SubmissionRemarkResponse(
                remark.getId(),
                remark.getSubmission().getId(),
                remark.getSubmission().getTitle(),
                remark.getMessage(),
                remark.getTeacher().getFullName(),
                remark.getCreatedAt()
        );
    }
}
