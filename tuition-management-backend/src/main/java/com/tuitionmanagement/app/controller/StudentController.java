package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.dto.student.StudentDashboardSummaryResponse;
import com.tuitionmanagement.app.security.AppUserDetails;
import com.tuitionmanagement.app.service.StudentDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/students")
@PreAuthorize("hasRole('STUDENT')")
@RequiredArgsConstructor
public class StudentController {

    private final StudentDashboardService studentDashboardService;

    @GetMapping("/dashboard/summary")
    public StudentDashboardSummaryResponse getDashboardSummary(
            @AuthenticationPrincipal AppUserDetails userDetails
    ) {
        return studentDashboardService.getStudentSummary(userDetails.getId());
    }
}
