package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.cache.CacheNames;
import com.tuitionmanagement.app.cleanup.SubmissionRetentionPolicy;
import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.dto.student.StudentDashboardSummaryResponse;
import com.tuitionmanagement.app.exception.ResourceNotFoundException;
import com.tuitionmanagement.app.repository.RemarkRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class StudentDashboardService {

    private final UserRepository userRepository;
    private final SubmissionRepository submissionRepository;
    private final RemarkRepository remarkRepository;
    private final SubmissionRetentionPolicy retentionPolicy;
    private final Clock clock;

    @Cacheable(cacheNames = CacheNames.STUDENT_DASHBOARD_SUMMARY, key = "#studentId")
    @Transactional(readOnly = true)
    public StudentDashboardSummaryResponse getStudentSummary(Long studentId) {
        User student = userRepository.findByIdAndRole(studentId, RoleName.STUDENT)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found"));

        Instant cutoff = retentionPolicy.cutoff(Instant.now(clock));
        long total = submissionRepository.countByStudentIdAndDeletedAtIsNull(studentId);
        long pending = submissionRepository.countByStudentIdAndDeletedAtIsNullAndStatus(studentId, SubmissionStatus.SUBMITTED);
        long graded = submissionRepository.countByStudentIdAndDeletedAtIsNullAndGradeIsNotNull(studentId);
        long recentRemarks = remarkRepository.countBySubmissionStudentIdAndCreatedAtGreaterThanEqual(studentId, cutoff);

        return new StudentDashboardSummaryResponse(
                studentId,
                student.getSchoolClass() != null ? student.getSchoolClass().getClassLevel() : null,
                total,
                pending,
                graded,
                recentRemarks
        );
    }
}
