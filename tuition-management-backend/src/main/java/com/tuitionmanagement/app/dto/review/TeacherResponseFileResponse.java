package com.tuitionmanagement.app.dto.review;

import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;

import java.time.Instant;

public record TeacherResponseFileResponse(
        Long id,
        String fileId,
        String originalFilename,
        String fileUrl,
        String contentType,
        Long fileSizeBytes,
        String teacherName,
        Instant uploadedAt
) {

    public static TeacherResponseFileResponse from(TeacherResponseFile responseFile) {
        return new TeacherResponseFileResponse(
                responseFile.getId(),
                responseFile.getFileId(),
                responseFile.getOriginalFilename(),
                responseFile.getFileUrl(),
                responseFile.getContentType(),
                responseFile.getFileSizeBytes(),
                responseFile.getTeacher().getFullName(),
                responseFile.getCreatedAt()
        );
    }
}
