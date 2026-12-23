package com.tuitionmanagement.app.cache;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tuitionmanagement.app.domain.enums.ClassLevel;
import com.tuitionmanagement.app.dto.teacher.ClassStatsResponse;
import com.tuitionmanagement.app.dto.teacher.DashboardStatsResponse;
import com.tuitionmanagement.app.dto.teacher.StudentManagementResponse;
import com.tuitionmanagement.app.dto.teacher.TodaySubmissionStatusResponse;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CacheResilienceAndInvalidationTest {

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void typedJsonRedisSerializerRoundTripsRecordsAndLists() {
        TypedJsonRedisSerializer<DashboardStatsResponse> statsSerializer =
                new TypedJsonRedisSerializer<>(objectMapper, DashboardStatsResponse.class);
        DashboardStatsResponse original = new DashboardStatsResponse(
                51, 26, 25, 320, 40, 10, 270, 20, 15, 5,
                Map.of("CLASS_9", new ClassStatsResponse(ClassLevel.CLASS_9, 26, 160, 20, 5, 135, 10, 7, 3))
        );

        byte[] bytes = statsSerializer.serialize(original);
        DashboardStatsResponse restored = statsSerializer.deserialize(bytes);
        assertThat(restored).isEqualTo(original);

        JavaType rosterType = objectMapper.getTypeFactory()
                .constructCollectionType(List.class, StudentManagementResponse.class);
        TypedJsonRedisSerializer<List<StudentManagementResponse>> rosterSerializer =
                new TypedJsonRedisSerializer<>(objectMapper, rosterType);
        List<StudentManagementResponse> roster = List.of(
                new StudentManagementResponse(1L, "Test Student", "test@example.com", ClassLevel.CLASS_9, "9-01", null, true,
                        new TodaySubmissionStatusResponse(true, false, false))
        );
        List<StudentManagementResponse> restoredRoster = rosterSerializer.deserialize(rosterSerializer.serialize(roster));
        assertThat(restoredRoster).hasSize(1);
        assertThat(restoredRoster.get(0).fullName()).isEqualTo("Test Student");
    }

    @Test
    void instrumentedCacheTracksHitsMissesAndInvalidates() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        InstrumentedCacheManager manager = new InstrumentedCacheManager(
                new ConcurrentMapCacheManager(CacheNames.TEACHER_DASHBOARD_STATS, CacheNames.STUDENT_DASHBOARD_SUMMARY),
                meterRegistry,
                "in-memory"
        );
        CacheInvalidationService invalidationService = new CacheInvalidationService(manager);

        Cache cache = manager.getCache(CacheNames.TEACHER_DASHBOARD_STATS);
        assertThat(cache.get("global")).isNull(); // 1 miss
        cache.put("global", "cached-stats");
        for (int i = 0; i < 9; i++) {
            assertThat(cache.get("global").get()).isEqualTo("cached-stats"); // 9 hits
        }

        var stats = manager.snapshotStats().get(CacheNames.TEACHER_DASHBOARD_STATS);
        assertThat(stats.hits()).isEqualTo(9);
        assertThat(stats.misses()).isEqualTo(1);
        assertThat(stats.hitRatePercent()).isEqualTo(90.0);

        invalidationService.evictAfterSubmissionMutation(1L, ClassLevel.CLASS_9);
        assertThat(cache.get("global")).isNull();
    }

    @Test
    void resilientErrorHandlerSwallowsRedisFailuresAndRecordsMetrics() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ResilientCacheErrorHandler handler = new ResilientCacheErrorHandler(meterRegistry);
        Cache brokenCache = mock(Cache.class);
        when(brokenCache.getName()).thenReturn(CacheNames.TEACHER_DASHBOARD_STATS);

        assertThatCode(() -> handler.handleCacheGetError(new RuntimeException("Redis down"), brokenCache, "global"))
                .doesNotThrowAnyException();
        assertThatCode(() -> handler.handleCachePutError(new RuntimeException("Redis down"), brokenCache, "global", "val"))
                .doesNotThrowAnyException();

        assertThat(meterRegistry.counter("tuition.cache.errors", "cache", CacheNames.TEACHER_DASHBOARD_STATS, "operation", "get").count())
                .isEqualTo(1.0);
        assertThat(meterRegistry.counter("tuition.cache.errors", "cache", CacheNames.TEACHER_DASHBOARD_STATS, "operation", "put").count())
                .isEqualTo(1.0);
    }
}
