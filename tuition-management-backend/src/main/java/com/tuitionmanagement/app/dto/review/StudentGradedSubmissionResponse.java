package com.tuitionmanagement.app.dto.review;

import com.tuitionmanagement.app.domain.entity.Submission;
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
        List<TeacherResponseFileResponse> responseFiles
) {

    public static StudentGradedSubmissionResponse from(Submission submission) {
        return new StudentGradedSubmissionResponse(
                submission.getId(),
                submission.getTitle(),
                submission.getType(),
                submission.getStatus(),
                submission.getGrade(),
                submission.getSubmittedAt(),
                submission.getReviewedAt(),
                submission.getFileUrl(),
                submission.getRemarks().stream().map(SubmissionRemarkResponse::from).toList(),
                submission.getTeacherResponseFiles().stream().map(TeacherResponseFileResponse::from).toList()
        );
    }
}
