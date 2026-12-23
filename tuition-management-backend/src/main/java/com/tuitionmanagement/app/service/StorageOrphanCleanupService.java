package com.tuitionmanagement.app.service;

import com.tuitionmanagement.app.domain.enums.StorageProviderType;
import com.tuitionmanagement.app.repository.SubmissionRepository;
import com.tuitionmanagement.app.repository.TeacherResponseFileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class StorageOrphanCleanupService {

    private final StorageService storageService;
    private final SubmissionRepository submissionRepository;
    private final TeacherResponseFileRepository responseFileRepository;

    public int cleanupOrphans() {
        StorageProviderType activeProvider = storageService.getActiveProvider();
        return cleanupOrphansForProvider(activeProvider);
    }

    public int cleanupOrphansForProvider(StorageProviderType provider) {
        List<String> storedKeys = storageService.listObjectKeys(provider, "");
        if (storedKeys.isEmpty()) {
            return 0;
        }

        Set<String> referenced = new HashSet<>();
        referenced.addAll(submissionRepository.findActiveFileIdsByStorageProvider(provider));
        referenced.addAll(responseFileRepository.findActiveFileIdsByStorageProvider(provider));

        int deleted = 0;
        for (String key : storedKeys) {
            if (!referenced.contains(key)) {
                try {
                    storageService.deleteFile(provider, key);
                    deleted++;
                    log.info("Deleted orphaned object provider={} key={}", provider, key);
                } catch (RuntimeException exception) {
                    log.error("Failed to delete orphaned object provider={} key={}", provider, key, exception);
                }
            }
        }
        return deleted;
    }
}
