package com.tuitionmanagement.app.cache;

import com.tuitionmanagement.app.domain.enums.ClassLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
@RequiredArgsConstructor
@Slf4j
public class CacheInvalidationService {

    private final CacheManager cacheManager;

    public void evictAfterSubmissionMutation(Long studentId, ClassLevel classLevel) {
        runAfterCommit(() -> {
            evictKey(CacheNames.TEACHER_DASHBOARD_STATS, "global");
            if (classLevel != null) {
                evictKey(CacheNames.TEACHER_CLASS_STATS, classLevel.name());
                evictKey(CacheNames.TEACHER_CLASS_ROSTER, classLevel.name());
            }
            if (studentId != null) {
                evictKey(CacheNames.STUDENT_DASHBOARD_SUMMARY, String.valueOf(studentId));
                evictKey(CacheNames.STUDENT_DASHBOARD_SUMMARY, studentId);
            }
        });
    }

    public void evictAfterStudentMutation(Long studentId, ClassLevel classLevel) {
        evictAfterSubmissionMutation(studentId, classLevel);
    }

    public void evictAfterReviewMutation(Long studentId, ClassLevel classLevel) {
        evictAfterSubmissionMutation(studentId, classLevel);
    }

    public void evictAllDashboards() {
        runAfterCommit(() -> {
            clearCache(CacheNames.TEACHER_DASHBOARD_STATS);
            clearCache(CacheNames.TEACHER_CLASS_STATS);
            clearCache(CacheNames.TEACHER_CLASS_ROSTER);
            clearCache(CacheNames.STUDENT_DASHBOARD_SUMMARY);
        });
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private void evictKey(String cacheName, Object key) {
        try {
            Cache cache = cacheManager.getCache(cacheName);
            if (cache != null) {
                cache.evict(key);
            }
        } catch (RuntimeException exception) {
            log.warn("Failed to evict cache={} key={}: {}", cacheName, key, exception.getMessage());
        }
    }

    private void clearCache(String cacheName) {
        try {
            Cache cache = cacheManager.getCache(cacheName);
            if (cache != null) {
                cache.clear();
            }
        } catch (RuntimeException exception) {
            log.warn("Failed to clear cache={}: {}", cacheName, exception.getMessage());
        }
    }
}
