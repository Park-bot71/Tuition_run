package com.tuitionmanagement.app.dto.submission;

import com.tuitionmanagement.app.domain.entity.Remark;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.StorageProviderType;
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
        List<TeacherResponseFileResponse> responseFiles,
        StorageProviderType storageProvider,
        boolean fileExpired
) {

    public static SubmissionResponse from(Submission submission) {
        return from(submission, submission.getRemarks(), submission.getTeacherResponseFiles());
    }

    public static SubmissionResponse from(
            Submission submission,
            List<Remark> remarks,
            List<TeacherResponseFile> responseFiles
    ) {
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
                remarks.stream().map(RemarkResponse::from).toList(),
                responseFiles.stream().map(TeacherResponseFileResponse::from).toList(),
                submission.getStorageProvider(),
                submission.getFileDeletedAt() != null
        );
    }
}
