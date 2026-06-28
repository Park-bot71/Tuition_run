package com.tuitionmanagement.app.service.impl;

import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.User;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.domain.enums.SubmissionStatus;
import com.tuitionmanagement.app.domain.enums.SubmissionType;
import com.tuitionmanagement.app.dto.StoredFileMetadata;
import com.tuitionmanagement.app.dto.submission.SubmissionResponse;
import com.tuitionmanagement.app.dto.submission.SubmissionUploadRequest;
import com.tuitionmanagement.app.exception.BadRequestException;
import com.tuitionmanagement.app.exception.ResourceNotFoundException;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.UserRepository;
import com.tuitionmanagement.app.service.StorageService;
import com.tuitionmanagement.app.service.SubmissionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class SubmissionServiceImpl implements SubmissionService {

    private final UserRepository userRepository;
    private final SubmissionRepository submissionRepository;
    private final StorageService storageService;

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

        Submission submission = new Submission();
        submission.setStudent(student);
        submission.setSchoolClass(student.getSchoolClass());
        submission.setType(submissionType);
        submission.setStatus(SubmissionStatus.SUBMITTED);
        submission.setTitle(request.getTitle().trim());
        submission.setFileUrl(storedFile.fileUrl());
        submission.setFileId(storedFile.fileId());
        submission.setOriginalFilename(storedFile.originalFilename());
        submission.setContentType(storedFile.contentType());
        submission.setFileSizeBytes(storedFile.fileSizeBytes());

        return SubmissionResponse.from(submissionRepository.save(submission));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SubmissionResponse> listOwnSubmissions(Long studentId) {
        return submissionRepository.findByStudentIdAndDeletedAtIsNullOrderBySubmittedAtDesc(studentId)
                .stream()
                .map(SubmissionResponse::from)
                .toList();
    }

    private SubmissionType parseSubmissionType(String value) {
        try {
            return SubmissionType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException exception) {
            throw new BadRequestException("Submission type must be homework, exam, or punishment");
        }
    }
}
