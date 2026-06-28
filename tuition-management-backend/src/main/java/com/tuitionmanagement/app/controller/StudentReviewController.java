package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.dto.review.StudentGradedSubmissionResponse;
import com.tuitionmanagement.app.dto.review.SubmissionRemarkResponse;
import com.tuitionmanagement.app.security.AppUserDetails;
import com.tuitionmanagement.app.service.StudentReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/students")
@PreAuthorize("hasRole('STUDENT')")
@RequiredArgsConstructor
public class StudentReviewController {

    private final StudentReviewService studentReviewService;

    @GetMapping("/remarks/recent")
    public List<SubmissionRemarkResponse> listRecentRemarks(@AuthenticationPrincipal AppUserDetails userDetails) {
        return studentReviewService.listRecentRemarks(userDetails.getId());
    }

    @GetMapping("/submissions/graded")
    public List<StudentGradedSubmissionResponse> listOwnGradedSubmissions(
            @AuthenticationPrincipal AppUserDetails userDetails
    ) {
        return studentReviewService.listOwnGradedSubmissions(userDetails.getId());
    }
}
