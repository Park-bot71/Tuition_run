package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.dto.review.StudentGradedSubmissionResponse;
import com.tuitionmanagement.app.dto.review.SubmissionRemarkResponse;

import java.util.List;

public interface StudentReviewService {

    List<SubmissionRemarkResponse> listRecentRemarks(Long studentId);

    List<StudentGradedSubmissionResponse> listOwnGradedSubmissions(Long studentId);
}
