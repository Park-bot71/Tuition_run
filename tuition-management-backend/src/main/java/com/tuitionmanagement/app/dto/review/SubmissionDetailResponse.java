package com.tuitionmanagement.app.dto.review;

import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;

import java.time.Instant;
import java.util.List;

public record SubmissionDetailResponse(
        Long id,
        String title,
        SubmissionType type,
        SubmissionStatus status,
        String grade,
        Instant submittedAt,
        Instant reviewedAt,
        Long studentId,
        String studentName,
        String studentEmail,
        ClassLevel classLevel,
        String fileId,
        String fileUrl,
        String originalFilename,
        String contentType,
        Long fileSizeBytes,
        List<SubmissionRemarkResponse> remarks,
        List<TeacherResponseFileResponse> responseFiles
) {

    public static SubmissionDetailResponse from(Submission submission) {
        return new SubmissionDetailResponse(
                submission.getId(),
                submission.getTitle(),
                submission.getType(),
                submission.getStatus(),
                submission.getGrade(),
                submission.getSubmittedAt(),
                submission.getReviewedAt(),
                submission.getStudent().getId(),
                submission.getStudent().getFullName(),
                submission.getStudent().getEmail(),
                submission.getSchoolClass().getClassLevel(),
                submission.getFileId(),
                submission.getFileUrl(),
                submission.getOriginalFilename(),
                submission.getContentType(),
                submission.getFileSizeBytes(),
                submission.getRemarks().stream().map(SubmissionRemarkResponse::from).toList(),
                submission.getTeacherResponseFiles().stream().map(TeacherResponseFileResponse::from).toList()
        );
    }
}
