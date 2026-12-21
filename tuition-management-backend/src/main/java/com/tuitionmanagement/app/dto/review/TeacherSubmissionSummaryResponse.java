package com.tuitionmanagement.app.dto.review;

import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;

import java.time.Instant;

public record TeacherSubmissionSummaryResponse(
        Long id,
        String title,
        SubmissionType type,
        SubmissionStatus status,
        String grade,
        Instant submittedAt,
        Instant reviewedAt,
        Long studentId,
        String studentName,
        ClassLevel classLevel,
        String fileUrl,
        StorageProviderType storageProvider,
        boolean fileExpired
) {

    public static TeacherSubmissionSummaryResponse from(Submission submission) {
        return new TeacherSubmissionSummaryResponse(
                submission.getId(),
                submission.getTitle(),
                submission.getType(),
                submission.getStatus(),
                submission.getGrade(),
                submission.getSubmittedAt(),
                submission.getReviewedAt(),
                submission.getStudent().getId(),
                submission.getStudent().getFullName(),
                submission.getSchoolClass().getClassLevel(),
                submission.getFileUrl(),
                submission.getStorageProvider(),
                submission.getFileDeletedAt() != null
        );
    }
}
