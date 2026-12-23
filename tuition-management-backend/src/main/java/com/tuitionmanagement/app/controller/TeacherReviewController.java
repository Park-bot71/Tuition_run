package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.dto.common.PageResponse;
import com.tuitionmanagement.app.dto.review.GradeRequest;
import com.tuitionmanagement.app.dto.review.RemarkRequest;
import com.tuitionmanagement.app.dto.review.ResponseFileUploadRequest;
import com.tuitionmanagement.app.dto.review.SubmissionDetailResponse;
import com.tuitionmanagement.app.dto.review.SubmissionRemarkResponse;
import com.tuitionmanagement.app.dto.review.TeacherResponseFileResponse;
import com.tuitionmanagement.app.dto.review.TeacherSubmissionSummaryResponse;
import com.tuitionmanagement.app.security.AppUserDetails;
import com.tuitionmanagement.app.service.TeacherReviewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/teachers/submissions")
@PreAuthorize("hasRole('TEACHER')")
@RequiredArgsConstructor
public class TeacherReviewController {

    private final TeacherReviewService teacherReviewService;

    @GetMapping
    public List<TeacherSubmissionSummaryResponse> listSubmissions(
            @RequestParam(required = false) String classLevel,
            @RequestParam(required = false) String type
    ) {
        return teacherReviewService.listSubmissions(classLevel, type);
    }

    @GetMapping("/paged")
    public PageResponse<TeacherSubmissionSummaryResponse> listSubmissionsPaged(
            @RequestParam(required = false) String classLevel,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return teacherReviewService.listSubmissionsPaged(classLevel, type, status, page, size);
    }

    @GetMapping("/{submissionId}")
    public SubmissionDetailResponse getSubmissionDetail(@PathVariable @Min(1) Long submissionId) {
        return teacherReviewService.getSubmissionDetail(submissionId);
    }

    @PostMapping("/{submissionId}/remarks")
    public SubmissionRemarkResponse addRemark(
            @PathVariable @Min(1) Long submissionId,
            @AuthenticationPrincipal AppUserDetails userDetails,
            @Valid @RequestBody RemarkRequest request
    ) {
        return teacherReviewService.addRemark(submissionId, userDetails.getId(), request);
    }

    @PatchMapping("/{submissionId}/grade")
    public SubmissionDetailResponse assignGrade(
            @PathVariable @Min(1) Long submissionId,
            @Valid @RequestBody GradeRequest request
    ) {
        return teacherReviewService.assignGrade(submissionId, request);
    }

    @PostMapping(path = "/{submissionId}/response-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public TeacherResponseFileResponse uploadResponseFile(
            @PathVariable @Min(1) Long submissionId,
            @AuthenticationPrincipal AppUserDetails userDetails,
            @Valid @ModelAttribute ResponseFileUploadRequest request
    ) {
        return teacherReviewService.uploadResponseFile(submissionId, userDetails.getId(), request);
    }

    @PatchMapping("/{submissionId}/reviewed")
    public SubmissionDetailResponse markReviewed(@PathVariable @Min(1) Long submissionId) {
        return teacherReviewService.markReviewed(submissionId);
    }
}
