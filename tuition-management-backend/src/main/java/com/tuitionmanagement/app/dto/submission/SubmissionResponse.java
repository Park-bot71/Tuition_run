package com.tuitionmanagement.app.dto.submission;

import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;
import com.tuitionmanagement.app.dto.review.TeacherResponseFileResponse;

import java.time.Instant;
import java.util.List;

public record SubmissionResponse(
        Long id,
        String title,
        SubmissionType type,
        SubmissionStatus status,
        ClassLevel classLevel,
        String fileId,
        String fileUrl,
        String originalFilename,
        String contentType,
        Long fileSizeBytes,
        String grade,
        Instant submittedAt,
        Instant reviewedAt,
        List<RemarkResponse> remarks,
        List<TeacherResponseFileResponse> responseFiles
) {

    public static SubmissionResponse from(Submission submission) {
        List<RemarkResponse> remarks = submission.getRemarks()
                .stream()
                .map(RemarkResponse::from)
                .toList();
        List<TeacherResponseFileResponse> responseFiles = submission.getTeacherResponseFiles()
                .stream()
                .map(TeacherResponseFileResponse::from)
                .toList();

        return new SubmissionResponse(
                submission.getId(),
                submission.getTitle(),
                submission.getType(),
                submission.getStatus(),
                submission.getSchoolClass().getClassLevel(),
                submission.getFileId(),
                submission.getFileUrl(),
                submission.getOriginalFilename(),
                submission.getContentType(),
                submission.getFileSizeBytes(),
                submission.getGrade(),
                submission.getSubmittedAt(),
                submission.getReviewedAt(),
                remarks,
                responseFiles
        );
    }
}
