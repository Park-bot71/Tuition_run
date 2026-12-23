package com.tuitionmanagement.app.dto.review;

import com.tuitionmanagement.app.domain.entity.Remark;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;

import java.time.Instant;
import java.util.List;

public record StudentGradedSubmissionResponse(
        Long id,
        String title,
        SubmissionType type,
        SubmissionStatus status,
        String grade,
        Instant submittedAt,
        Instant reviewedAt,
        String fileUrl,
        List<SubmissionRemarkResponse> remarks,
        List<TeacherResponseFileResponse> responseFiles,
        StorageProviderType storageProvider,
        boolean fileExpired
) {

    public static StudentGradedSubmissionResponse from(Submission submission) {
        return from(submission, submission.getRemarks(), submission.getTeacherResponseFiles());
    }

    public static StudentGradedSubmissionResponse from(
            Submission submission,
            List<Remark> remarks,
            List<TeacherResponseFile> responseFiles
    ) {
        return new StudentGradedSubmissionResponse(
                submission.getId(),
                submission.getTitle(),
                submission.getType(),
                submission.getStatus(),
                submission.getGrade(),
                submission.getSubmittedAt(),
                submission.getReviewedAt(),
                submission.getFileUrl(),
                remarks.stream().map(SubmissionRemarkResponse::from).toList(),
                responseFiles.stream().map(TeacherResponseFileResponse::from).toList(),
                submission.getStorageProvider(),
                submission.getFileDeletedAt() != null
        );
    }
}
