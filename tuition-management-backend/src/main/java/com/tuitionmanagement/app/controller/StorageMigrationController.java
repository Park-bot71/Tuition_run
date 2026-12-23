package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.dto.storage.CreateMigrationRequest;
import com.tuitionmanagement.app.dto.storage.MigrationJobResponse;
import com.tuitionmanagement.app.service.StorageMigrationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/admin/storage/migrations")
@PreAuthorize("hasRole('TEACHER')")
@RequiredArgsConstructor
public class StorageMigrationController {

    private final StorageMigrationService migrationService;

    @PostMapping
    public ResponseEntity<MigrationJobResponse> startMigration(
            @Valid @RequestBody CreateMigrationRequest request,
            @RequestParam(defaultValue = "true") boolean async
    ) {
        MigrationJobResponse response = migrationService.startMigration(request, async);
        return async ? ResponseEntity.accepted().body(response) : ResponseEntity.ok(response);
    }

    @GetMapping
    public List<MigrationJobResponse> listJobs() {
        return migrationService.listJobs();
    }

    @GetMapping("/{jobId}")
    public MigrationJobResponse getJob(@PathVariable @Min(1) Long jobId) {
        return migrationService.getJob(jobId);
    }

    @PostMapping("/{jobId}/retry")
    public MigrationJobResponse retryJob(@PathVariable @Min(1) Long jobId) {
        return migrationService.retryFailedItems(jobId);
    }

    @PostMapping("/{jobId}/rollback")
    public MigrationJobResponse rollbackJob(@PathVariable @Min(1) Long jobId) {
        return migrationService.rollbackJob(jobId);
    }
}
