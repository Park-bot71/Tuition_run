package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.cleanup.SubmissionRetentionPolicy;
import com.tuitionmanagement.app.domain.entity.Remark;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import com.tuitionmanagement.app.dto.review.StudentGradedSubmissionResponse;
import com.tuitionmanagement.app.dto.review.SubmissionRemarkResponse;
import com.tuitionmanagement.app.repository.RemarkRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import com.tuitionmanagement.app.service.StudentReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StudentReviewServiceImpl implements StudentReviewService {

    private final RemarkRepository remarkRepository;
    private final SubmissionRepository submissionRepository;
    private final TeacherResponseFileRepository responseFileRepository;
    private final SubmissionRetentionPolicy retentionPolicy;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<SubmissionRemarkResponse> listRecentRemarks(Long studentId) {
        Instant cutoff = retentionPolicy.cutoff(Instant.now(clock));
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
        List<Submission> submissions = submissionRepository
                .findByStudentIdAndDeletedAtIsNullAndGradeIsNotNullOrderByReviewedAtDescSubmittedAtDesc(studentId);
        if (submissions.isEmpty()) {
            return List.of();
        }
        List<Long> ids = submissions.stream().map(Submission::getId).toList();
        Map<Long, List<Remark>> remarksBySubmission = remarkRepository.findBySubmissionIdInWithTeacher(ids)
                .stream()
                .collect(Collectors.groupingBy(r -> r.getSubmission().getId()));
        Map<Long, List<TeacherResponseFile>> filesBySubmission = responseFileRepository
                .findBySubmissionIdInWithTeacher(ids)
                .stream()
                .collect(Collectors.groupingBy(f -> f.getSubmission().getId()));

        return submissions.stream()
                .map(s -> StudentGradedSubmissionResponse.from(
                        s,
                        remarksBySubmission.getOrDefault(s.getId(), List.of()),
                        filesBySubmission.getOrDefault(s.getId(), List.of())
                ))
                .toList();
    }
}
