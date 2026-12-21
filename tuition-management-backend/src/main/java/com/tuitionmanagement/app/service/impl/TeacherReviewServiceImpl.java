package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.cache.CacheInvalidationService;
import com.tuitionmanagement.app.domain.entity.Remark;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.domain.enums.DomainEventType;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.dto.common.PageResponse;
import com.tuitionmanagement.app.dto.review.GradeRequest;
import com.tuitionmanagement.app.dto.review.RemarkRequest;
import com.tuitionmanagement.app.dto.review.ResponseFileUploadRequest;
import com.tuitionmanagement.app.dto.review.SubmissionDetailResponse;
import com.tuitionmanagement.app.dto.review.SubmissionRemarkResponse;
import com.tuitionmanagement.app.dto.review.TeacherResponseFileResponse;
import com.tuitionmanagement.app.dto.review.TeacherSubmissionSummaryResponse;
import com.tuitionmanagement.app.event.OutboxEventPublisher;
import com.tuitionmanagement.app.exception.BadRequestException;
import com.tuitionmanagement.app.exception.ResourceNotFoundException;
import com.tuitionmanagement.app.repository.RemarkRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import com.tuitionmanagement.app.service.StorageService;
import com.tuitionmanagement.app.service.TeacherReviewService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class TeacherReviewServiceImpl implements TeacherReviewService {

    private final SubmissionRepository submissionRepository;
    private final RemarkRepository remarkRepository;
    private final TeacherResponseFileRepository responseFileRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final CacheInvalidationService cacheInvalidationService;
    private final OutboxEventPublisher outboxEventPublisher;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<TeacherSubmissionSummaryResponse> listSubmissions(String classLevel, String type) {
        return submissionRepository.findForTeacherReview(parseClassLevel(classLevel), parseSubmissionType(type))
                .stream()
                .map(TeacherSubmissionSummaryResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<TeacherSubmissionSummaryResponse> listSubmissionsPaged(
            String classLevel,
            String type,
            String status,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Page<Submission> result = submissionRepository.findForTeacherReviewPaged(
                parseClassLevel(classLevel),
                parseSubmissionType(type),
                parseSubmissionStatus(status),
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "submittedAt", "id"))
        );
        return PageResponse.from(result, TeacherSubmissionSummaryResponse::from);
    }

    @Override
    @Transactional(readOnly = true)
    public SubmissionDetailResponse getSubmissionDetail(Long submissionId) {
        return buildDetailResponse(findSubmission(submissionId));
    }

    @Override
    @Transactional
    public SubmissionRemarkResponse addRemark(Long submissionId, Long teacherId, RemarkRequest request) {
        Submission submission = findSubmission(submissionId);
        User teacher = findTeacher(teacherId);

        Remark remark = new Remark();
        remark.setSubmission(submission);
        remark.setTeacher(teacher);
        remark.setMessage(request.message().trim());

        Remark saved = remarkRepository.save(remark);
        cacheInvalidationService.evictAfterReviewMutation(
                submission.getStudent().getId(),
                submission.getSchoolClass().getClassLevel()
        );
        outboxEventPublisher.publish(
                DomainEventType.RemarkAdded,
                "Submission",
                String.valueOf(submission.getId()),
                "submission:" + submission.getId(),
                Map.of(
                        "submissionId", submission.getId(),
                        "remarkId", saved.getId(),
                        "studentId", submission.getStudent().getId(),
                        "teacherId", teacher.getId(),
                        "actorUserId", teacher.getId(),
                        "teacherName", teacher.getFullName(),
                        "title", submission.getTitle(),
                        "message", saved.getMessage()
                )
        );
        return SubmissionRemarkResponse.from(saved);
    }

    @Override
    @Transactional
    public SubmissionDetailResponse assignGrade(Long submissionId, GradeRequest request) {
        Submission submission = findSubmission(submissionId);
        submission.setGrade(request.grade().trim());
        submission.setStatus(SubmissionStatus.GRADED);
        submission.setReviewedAt(Instant.now(clock));

        Submission saved = submissionRepository.save(submission);
        cacheInvalidationService.evictAfterReviewMutation(
                saved.getStudent().getId(),
                saved.getSchoolClass().getClassLevel()
        );
        outboxEventPublisher.publish(
                DomainEventType.SubmissionGraded,
                "Submission",
                String.valueOf(saved.getId()),
                "submission:" + saved.getId(),
                Map.of(
                        "submissionId", saved.getId(),
                        "studentId", saved.getStudent().getId(),
                        "classLevel", saved.getSchoolClass().getClassLevel().name(),
                        "title", saved.getTitle(),
                        "grade", saved.getGrade()
                )
        );
        return buildDetailResponse(saved);
    }

    @Override
    @Transactional
    public TeacherResponseFileResponse uploadResponseFile(
            Long submissionId,
            Long teacherId,
            ResponseFileUploadRequest request
    ) {
        Submission submission = findSubmission(submissionId);
        User teacher = findTeacher(teacherId);
        MultipartFile file = request.getFile();

        StoredFileMetadata storedFile = storageService.uploadFile(file, "teacher-responses/%d".formatted(submission.getId()));
        registerRollbackCleanup(storedFile);

        TeacherResponseFile responseFile = new TeacherResponseFile();
        responseFile.setSubmission(submission);
        responseFile.setTeacher(teacher);
        responseFile.setOriginalFilename(storedFile.originalFilename());
        responseFile.setFileUrl(storedFile.fileUrl());
        responseFile.setFileId(storedFile.fileId());
        responseFile.setStorageProvider(storedFile.storageProvider());
        responseFile.setFileChecksum(storedFile.checksum());
        responseFile.setContentType(storedFile.contentType());
        responseFile.setFileSizeBytes(storedFile.fileSizeBytes());

        return TeacherResponseFileResponse.from(responseFileRepository.save(responseFile));
    }

    @Override
    @Transactional
    public SubmissionDetailResponse markReviewed(Long submissionId) {
        Submission submission = findSubmission(submissionId);
        if (submission.getGrade() == null || submission.getGrade().isBlank()) {
            submission.setStatus(SubmissionStatus.REVIEWED);
        } else {
            submission.setStatus(SubmissionStatus.GRADED);
        }
        submission.setReviewedAt(Instant.now(clock));

        Submission saved = submissionRepository.save(submission);
        cacheInvalidationService.evictAfterReviewMutation(
                saved.getStudent().getId(),
                saved.getSchoolClass().getClassLevel()
        );
        return buildDetailResponse(saved);
    }

    private SubmissionDetailResponse buildDetailResponse(Submission submission) {
        List<Remark> remarks = remarkRepository.findBySubmissionIdOrderByCreatedAtAsc(submission.getId());
        List<TeacherResponseFile> files = responseFileRepository.findBySubmissionId(submission.getId());
        return SubmissionDetailResponse.from(submission, remarks, files);
    }

    private void registerRollbackCleanup(StoredFileMetadata storedFile) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != TransactionSynchronization.STATUS_COMMITTED) {
                    try {
                        storageService.deleteFile(storedFile.storageProvider(), storedFile.fileId());
                        log.info("Cleaned up orphaned response file after rollback provider={} fileId={}",
                                storedFile.storageProvider(), storedFile.fileId());
                    } catch (RuntimeException exception) {
                        log.error("Failed to clean up orphaned response file after rollback provider={} fileId={}",
                                storedFile.storageProvider(), storedFile.fileId(), exception);
                    }
                }
            }
        });
    }

    private Submission findSubmission(Long submissionId) {
        return submissionRepository.findActiveWithStudentAndSchoolClassById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found"));
    }

    private User findTeacher(Long teacherId) {
        return userRepository.findByIdAndRole(teacherId, RoleName.TEACHER)
                .orElseThrow(() -> new ResourceNotFoundException("Teacher not found"));
    }

    private ClassLevel parseClassLevel(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized = value.trim()
                .toUpperCase(Locale.ROOT)
                .replace("-", "_")
                .replace(" ", "_");
        if ("9".equals(normalized)) {
            normalized = "CLASS_9";
        } else if ("10".equals(normalized)) {
            normalized = "CLASS_10";
        }

        try {
            return ClassLevel.valueOf(normalized);
        } catch (RuntimeException exception) {
            throw new BadRequestException("Class level must be CLASS_9, CLASS_10, 9, or 10");
        }
    }

    private SubmissionType parseSubmissionType(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return SubmissionType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new BadRequestException("Submission type must be homework, exam, or punishment");
        }
    }

    private SubmissionStatus parseSubmissionStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return SubmissionStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new BadRequestException("Submission status must be SUBMITTED, UNDER_REVIEW, REVIEWED, or GRADED");
        }
    }
}
