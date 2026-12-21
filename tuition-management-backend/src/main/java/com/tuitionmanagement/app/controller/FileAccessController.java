package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.domain.entity.Submission;
import com.tuitionmanagement.app.domain.entity.TeacherResponseFile;
import com.tuitionmanagement.app.domain.enums.RoleName;
import com.tuitionmanagement.app.dto.storage.SignedDownloadUrlResponse;
import com.tuitionmanagement.app.exception.ResourceGoneException;
import com.tuitionmanagement.app.exception.ResourceNotFoundException;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import com.tuitionmanagement.app.security.AppUserDetails;
import com.tuitionmanagement.app.service.StorageService;
import com.tuitionmanagement.app.service.impl.LocalFileStorageService;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

@Validated
@RestController
@RequestMapping("/api/files")
@PreAuthorize("hasAnyRole('TEACHER', 'STUDENT')")
@RequiredArgsConstructor
public class FileAccessController {

    private final SubmissionRepository submissionRepository;
    private final TeacherResponseFileRepository responseFileRepository;
    private final StorageService storageService;
    private final LocalFileStorageService localFileStorageService;

    @Value("${storage.signed-url-ttl-minutes:15}")
    private long signedUrlTtlMinutes;

    @GetMapping("/submissions/{submissionId}/download-url")
    public SignedDownloadUrlResponse getSubmissionDownloadUrl(
            @PathVariable @Min(1) Long submissionId,
            @AuthenticationPrincipal AppUserDetails userDetails
    ) {
        Submission submission = findAuthorizedSubmission(submissionId, userDetails);
        ensureFileAvailable(submission.getFileDeletedAt(), submission.getFileId());
        Duration ttl = Duration.ofMinutes(signedUrlTtlMinutes);
        String url = storageService.generateSignedDownloadUrl(submission.getStorageProvider(), submission.getFileId(), ttl);
        return new SignedDownloadUrlResponse(
                url,
                submission.getOriginalFilename(),
                submission.getContentType(),
                submission.getFileSizeBytes(),
                submission.getStorageProvider(),
                Instant.now().plus(ttl)
        );
    }

    @GetMapping("/submissions/{submissionId}/content")
    public ResponseEntity<byte[]> downloadSubmissionContent(
            @PathVariable @Min(1) Long submissionId,
            @AuthenticationPrincipal AppUserDetails userDetails
    ) {
        Submission submission = findAuthorizedSubmission(submissionId, userDetails);
        ensureFileAvailable(submission.getFileDeletedAt(), submission.getFileId());
        byte[] content = storageService.downloadFile(submission.getStorageProvider(), submission.getFileId());
        return buildFileResponse(content, submission.getOriginalFilename(), submission.getContentType());
    }

    @GetMapping("/response-files/{responseFileId}/download-url")
    public SignedDownloadUrlResponse getResponseFileDownloadUrl(
            @PathVariable @Min(1) Long responseFileId,
            @AuthenticationPrincipal AppUserDetails userDetails
    ) {
        TeacherResponseFile file = findAuthorizedResponseFile(responseFileId, userDetails);
        ensureFileAvailable(file.getFileDeletedAt(), file.getFileId());
        Duration ttl = Duration.ofMinutes(signedUrlTtlMinutes);
        String url = storageService.generateSignedDownloadUrl(file.getStorageProvider(), file.getFileId(), ttl);
        return new SignedDownloadUrlResponse(
                url,
                file.getOriginalFilename(),
                file.getContentType(),
                file.getFileSizeBytes(),
                file.getStorageProvider(),
                Instant.now().plus(ttl)
        );
    }

    @GetMapping("/response-files/{responseFileId}/content")
    public ResponseEntity<byte[]> downloadResponseFileContent(
            @PathVariable @Min(1) Long responseFileId,
            @AuthenticationPrincipal AppUserDetails userDetails
    ) {
        TeacherResponseFile file = findAuthorizedResponseFile(responseFileId, userDetails);
        ensureFileAvailable(file.getFileDeletedAt(), file.getFileId());
        byte[] content = storageService.downloadFile(file.getStorageProvider(), file.getFileId());
        return buildFileResponse(content, file.getOriginalFilename(), file.getContentType());
    }

    @GetMapping("/local/signed")
    @PreAuthorize("permitAll()")
    public ResponseEntity<byte[]> downloadSignedLocalFile(
            @RequestParam String key,
            @RequestParam long expires,
            @RequestParam String sig
    ) {
        if (!localFileStorageService.verifySignedRequest(key, expires, sig)) {
            throw new AccessDeniedException("Invalid or expired signed download URL");
        }
        byte[] content = localFileStorageService.downloadFile(key);
        String contentType = key.toLowerCase().endsWith(".pdf") ? "application/pdf" : "application/octet-stream";
        String filename = key.contains("/") ? key.substring(key.lastIndexOf('/') + 1) : key;
        return buildFileResponse(content, filename, contentType);
    }

    private Submission findAuthorizedSubmission(Long submissionId, AppUserDetails userDetails) {
        Submission submission = submissionRepository.findActiveWithStudentAndSchoolClassById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Submission not found"));
        if (userDetails.getRole() != RoleName.TEACHER
                && !submission.getStudent().getId().equals(userDetails.getId())) {
            throw new AccessDeniedException("You do not have access to this submission file");
        }
        return submission;
    }

    private TeacherResponseFile findAuthorizedResponseFile(Long responseFileId, AppUserDetails userDetails) {
        TeacherResponseFile file = responseFileRepository.findWithSubmissionAndStudentById(responseFileId)
                .orElseThrow(() -> new ResourceNotFoundException("Response file not found"));
        if (userDetails.getRole() != RoleName.TEACHER
                && !file.getSubmission().getStudent().getId().equals(userDetails.getId())) {
            throw new AccessDeniedException("You do not have access to this response file");
        }
        return file;
    }

    private void ensureFileAvailable(Instant fileDeletedAt, String fileId) {
        if (fileDeletedAt != null || fileId == null || fileId.isBlank()) {
            throw new ResourceGoneException("This file has expired and was removed per the retention policy");
        }
    }

    private ResponseEntity<byte[]> buildFileResponse(byte[] content, String filename, String contentType) {
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        if (contentType != null && !contentType.isBlank()) {
            try {
                mediaType = MediaType.parseMediaType(contentType);
            } catch (IllegalArgumentException ignored) {
                // fallback to octet-stream
            }
        }
        String safeFilename = filename == null || filename.isBlank() ? "file" : filename;
        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(safeFilename, StandardCharsets.UTF_8).build().toString())
                .body(content);
    }
}
