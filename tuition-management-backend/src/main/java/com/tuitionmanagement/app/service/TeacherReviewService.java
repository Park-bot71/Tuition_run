package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.dto.common.PageResponse;
import com.tuitionmanagement.app.dto.review.GradeRequest;
import com.tuitionmanagement.app.dto.review.RemarkRequest;
import com.tuitionmanagement.app.dto.review.ResponseFileUploadRequest;
import com.tuitionmanagement.app.dto.review.SubmissionDetailResponse;
import com.tuitionmanagement.app.dto.review.SubmissionRemarkResponse;
import com.tuitionmanagement.app.dto.review.TeacherResponseFileResponse;
import com.tuitionmanagement.app.dto.review.TeacherSubmissionSummaryResponse;

import java.util.List;

public interface TeacherReviewService {

    List<TeacherSubmissionSummaryResponse> listSubmissions(String classLevel, String type);

    PageResponse<TeacherSubmissionSummaryResponse> listSubmissionsPaged(
            String classLevel,
            String type,
            String status,
            int page,
            int size
    );

    SubmissionDetailResponse getSubmissionDetail(Long submissionId);

    SubmissionRemarkResponse addRemark(Long submissionId, Long teacherId, RemarkRequest request);

    SubmissionDetailResponse assignGrade(Long submissionId, GradeRequest request);

    TeacherResponseFileResponse uploadResponseFile(
            Long submissionId,
            Long teacherId,
            ResponseFileUploadRequest request
    );

    SubmissionDetailResponse markReviewed(Long submissionId);
}
