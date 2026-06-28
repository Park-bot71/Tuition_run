package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.dto.review.StudentGradedSubmissionResponse;
import com.tuitionmanagement.app.dto.review.SubmissionRemarkResponse;
import com.tuitionmanagement.app.repository.RemarkRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.service.StudentReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StudentReviewServiceImpl implements StudentReviewService {

    private final RemarkRepository remarkRepository;
    private final SubmissionRepository submissionRepository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<SubmissionRemarkResponse> listRecentRemarks(Long studentId) {
        Instant cutoff = Instant.now(clock).minus(10, ChronoUnit.DAYS);
        return remarkRepository.findBySubmissionStudentIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
                        studentId,
                        cutoff
                )
                .stream()
                .map(SubmissionRemarkResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentGradedSubmissionResponse> listOwnGradedSubmissions(Long studentId) {
        return submissionRepository.findByStudentIdAndDeletedAtIsNullAndGradeIsNotNullOrderByReviewedAtDescSubmittedAtDesc(studentId)
                .stream()
                .map(StudentGradedSubmissionResponse::from)
                .toList();
    }
}
