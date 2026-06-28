package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.dto.submission.SubmissionResponse;
import com.tuitionmanagement.app.dto.submission.SubmissionUploadRequest;
import com.tuitionmanagement.app.security.AppUserDetails;
import com.tuitionmanagement.app.service.SubmissionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/submissions")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TEACHER', 'STUDENT')")
public class SubmissionController {

    private final SubmissionService submissionService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('STUDENT')")
    public SubmissionResponse uploadSubmission(
            @AuthenticationPrincipal AppUserDetails userDetails,
            @Valid @ModelAttribute SubmissionUploadRequest request
    ) {
        return submissionService.uploadSubmission(userDetails.getId(), request);
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('STUDENT')")
    public List<SubmissionResponse> listOwnSubmissions(@AuthenticationPrincipal AppUserDetails userDetails) {
        return submissionService.listOwnSubmissions(userDetails.getId());
    }
}
