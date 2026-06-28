package com.tuitionmanagement.app.dto.submission;

import com.tuitionmanagement.app.domain.entity.Remark;

import java.time.Instant;

public record RemarkResponse(
        Long id,
        String message,
        String teacherName,
        Instant createdAt
) {

    public static RemarkResponse from(Remark remark) {
        return new RemarkResponse(
                remark.getId(),
                remark.getMessage(),
                remark.getTeacher().getFullName(),
                remark.getCreatedAt()
        );
    }
}
