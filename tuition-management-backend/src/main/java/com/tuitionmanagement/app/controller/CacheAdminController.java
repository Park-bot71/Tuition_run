package com.tuitionmanagement.app.controller;

import com.tuitionmanagement.app.cache.InstrumentedCacheManager;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.CacheManager;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/cache")
@PreAuthorize("hasRole('TEACHER')")
@RequiredArgsConstructor
public class CacheAdminController {

    private final CacheManager cacheManager;

    @GetMapping("/stats")
    public Map<String, Object> getCacheStats() {
        Map<String, Object> response = new LinkedHashMap<>();
        if (cacheManager instanceof InstrumentedCacheManager instrumented) {
            Map<String, InstrumentedCacheManager.CacheEntryStats> caches = instrumented.snapshotStats();
            long totalHits = caches.values().stream().mapToLong(InstrumentedCacheManager.CacheEntryStats::hits).sum();
            long totalMisses = caches.values().stream().mapToLong(InstrumentedCacheManager.CacheEntryStats::misses).sum();
            long totalErrors = caches.values().stream().mapToLong(InstrumentedCacheManager.CacheEntryStats::errors).sum();
            long totalLookups = totalHits + totalMisses;
            double hitRate = totalLookups == 0 ? 0.0 : (totalHits * 100.0) / totalLookups;

            response.put("backend", instrumented.getBackendType());
            response.put("totalHits", totalHits);
            response.put("totalMisses", totalMisses);
            response.put("totalErrors", totalErrors);
            response.put("overallHitRatePercent", Math.round(hitRate * 100.0) / 100.0);
            response.put("caches", caches);
        } else {
            response.put("backend", cacheManager.getClass().getSimpleName());
            response.put("caches", Map.of());
        }
        return response;
    }

    @PostMapping("/clear")
    public ResponseEntity<Map<String, String>> clearAll() {
        if (cacheManager instanceof InstrumentedCacheManager instrumented) {
            instrumented.clearAll();
        }
        return ResponseEntity.ok(Map.of("status", "cleared"));
    }
}
