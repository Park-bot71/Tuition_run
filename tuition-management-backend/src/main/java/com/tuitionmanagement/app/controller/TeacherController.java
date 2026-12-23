package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.dto.teacher.ClassStatsResponse;
import com.tuitionmanagement.app.dto.teacher.DashboardStatsResponse;
import com.tuitionmanagement.app.exception.BadRequestException;
import com.tuitionmanagement.app.service.TeacherDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

@RestController
@RequestMapping("/api/teachers")
@PreAuthorize("hasRole('TEACHER')")
@RequiredArgsConstructor
public class TeacherController {

    private final TeacherDashboardService teacherDashboardService;

    @GetMapping("/dashboard/stats")
    public DashboardStatsResponse getDashboardStats() {
        return teacherDashboardService.getDashboardStats();
    }

    @GetMapping("/dashboard/classes/{classLevel}/stats")
    public ClassStatsResponse getClassStats(@PathVariable String classLevel) {
        return teacherDashboardService.getClassStats(parseClassLevel(classLevel));
    }

    private ClassLevel parseClassLevel(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT).replace("-", "_");
        if ("9".equals(normalized) || "CLASS9".equals(normalized)) {
            normalized = "CLASS_9";
        } else if ("10".equals(normalized) || "CLASS10".equals(normalized)) {
            normalized = "CLASS_10";
        }
        try {
            return ClassLevel.valueOf(normalized);
        } catch (IllegalArgumentException exception) {
            throw new BadRequestException("Class level must be CLASS_9, CLASS_10, class-9, or class-10");
        }
    }
}
