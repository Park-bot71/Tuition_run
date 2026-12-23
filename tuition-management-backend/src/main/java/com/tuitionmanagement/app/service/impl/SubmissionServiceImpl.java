package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.cache.CacheInvalidationService;
import com.tuitionmanagement.app.cache.CacheNames;
import com.tuitionmanagement.app.domain.entity.Remark;
import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.DomainEventType;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.dto.common.PageResponse;
import com.tuitionmanagement.app.dto.submission.SubmissionResponse;
import com.tuitionmanagement.app.dto.submission.SubmissionUploadRequest;
import com.tuitionmanagement.app.event.OutboxEventPublisher;
import com.tuitionmanagement.app.exception.BadRequestException;
import com.tuitionmanagement.app.exception.ResourceNotFoundException;
import com.tuitionmanagement.app.repository.RemarkRepository;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import com.tuitionmanagement.app.service.StorageService;
import com.tuitionmanagement.app.service.SubmissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SubmissionServiceImpl implements SubmissionService {

    private final UserRepository userRepository;
    private final SubmissionRepository submissionRepository;
    private final RemarkRepository remarkRepository;
    private final TeacherResponseFileRepository responseFileRepository;
    private final StorageService storageService;
    private final CacheInvalidationService cacheInvalidationService;
    private final OutboxEventPublisher outboxEventPublisher;

    @Override
    @Transactional
    public SubmissionResponse uploadSubmission(Long studentId, SubmissionUploadRequest request) {
        User student = userRepository.findByIdAndRole(studentId, RoleName.STUDENT)
                .orElseThrow(() -> new ResourceNotFoundException("Student not found"));

        if (!student.isEnabled()) {
            throw new BadRequestException("Student account is disabled");
        }

        if (student.getSchoolClass() == null) {
            throw new BadRequestException("Student is not assigned to a class");
        }

        SubmissionType submissionType = parseSubmissionType(request.getType());
        StoredFileMetadata storedFile = storageService.uploadFile(
                request.getFile(),
                "students/%d/%s".formatted(student.getId(), submissionType.name().toLowerCase(Locale.ROOT))
        );
        registerRollbackCleanup(storedFile);

        Submission submission = new Submission();
        submission.setStudent(student);
        submission.setSchoolClass(student.getSchoolClass());
        submission.setType(submissionType);
        submission.setStatus(SubmissionStatus.SUBMITTED);
        submission.setTitle(request.getTitle().trim());
        submission.setFileUrl(storedFile.fileUrl());
        submission.setFileId(storedFile.fileId());
        submission.setStorageProvider(storedFile.storageProvider());
        submission.setFileChecksum(storedFile.checksum());
        submission.setOriginalFilename(storedFile.originalFilename());
        submission.setContentType(storedFile.contentType());
        submission.setFileSizeBytes(storedFile.fileSizeBytes());

        Submission saved = submissionRepository.save(submission);
        cacheInvalidationService.evictAfterSubmissionMutation(student.getId(), student.getSchoolClass().getClassLevel());
        outboxEventPublisher.publish(
                DomainEventType.SubmissionCreated,
                "Submission",
                String.valueOf(saved.getId()),
                "submission:" + saved.getId(),
                Map.of(
                        "submissionId", saved.getId(),
                        "studentId", student.getId(),
                        "studentName", student.getFullName(),
                        "actorUserId", student.getId(),
                        "classLevel", student.getSchoolClass().getClassLevel().name(),
                        "submissionType", saved.getType().name(),
                        "title", saved.getTitle()
                )
        );
        return SubmissionResponse.from(saved, List.of(), List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public List<SubmissionResponse> listOwnSubmissions(Long studentId) {
        List<Submission> submissions = submissionRepository
                .findByStudentIdAndDeletedAtIsNullOrderBySubmittedAtDesc(studentId);
        return mapWithBatchRelations(submissions);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<SubmissionResponse> listOwnSubmissionsPaged(Long studentId, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Page<Submission> result = submissionRepository.findByStudentIdAndDeletedAtIsNull(
                studentId,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "submittedAt", "id"))
        );
        List<SubmissionResponse> mapped = mapWithBatchRelations(result.getContent());
        return PageResponse.of(mapped, result.getNumber(), result.getSize(), result.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public SubmissionResponse getOwnSubmission(Long studentId, Long submissionId) {
        Submission submission = submissionRepository.findActiveWithStudentAndSchoolClassById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found"));
        if (!submission.getStudent().getId().equals(studentId)) {
            throw new AccessDeniedException("You do not have access to this submission");
        }
        List<Remark> remarks = remarkRepository.findBySubmissionIdOrderByCreatedAtAsc(submissionId);
        List<TeacherResponseFile> responseFiles = responseFileRepository.findBySubmissionId(submissionId);
        return SubmissionResponse.from(submission, remarks, responseFiles);
    }

    private List<SubmissionResponse> mapWithBatchRelations(List<Submission> submissions) {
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
                .map(s -> SubmissionResponse.from(
                        s,
                        remarksBySubmission.getOrDefault(s.getId(), List.of()),
                        filesBySubmission.getOrDefault(s.getId(), List.of())
                ))
                .toList();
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
                        log.info("Cleaned up orphaned upload after rollback provider={} fileId={}",
                                storedFile.storageProvider(), storedFile.fileId());
                    } catch (RuntimeException exception) {
                        log.error("Failed to clean up orphaned upload after rollback provider={} fileId={}",
                                storedFile.storageProvider(), storedFile.fileId(), exception);
                    }
                }
            }
        });
    }

    private SubmissionType parseSubmissionType(String value) {
        try {
            return SubmissionType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new BadRequestException("Submission type must be homework, exam, or punishment");
        }
    }
}
