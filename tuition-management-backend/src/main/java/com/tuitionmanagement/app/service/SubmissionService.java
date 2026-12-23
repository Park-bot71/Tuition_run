package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.dto.common.PageResponse;
import com.tuitionmanagement.app.dto.submission.SubmissionResponse;
import com.tuitionmanagement.app.dto.submission.SubmissionUploadRequest;

import java.util.List;

public interface SubmissionService {

    SubmissionResponse uploadSubmission(Long studentId, SubmissionUploadRequest request);

    List<SubmissionResponse> listOwnSubmissions(Long studentId);

    PageResponse<SubmissionResponse> listOwnSubmissionsPaged(Long studentId, int page, int size);

    SubmissionResponse getOwnSubmission(Long studentId, Long submissionId);
}
