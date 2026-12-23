package com.tuitionmanagement.app.cache;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;

@RequiredArgsConstructor
@Slf4j
public class ResilientCacheErrorHandler implements CacheErrorHandler {

    private final MeterRegistry meterRegistry;

    @Override
    public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
        record(cache, "get", key, exception);
    }

    @Override
    public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
        record(cache, "put", key, exception);
    }

    @Override
    public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
        record(cache, "evict", key, exception);
    }

    @Override
    public void handleCacheClearError(RuntimeException exception, Cache cache) {
        record(cache, "clear", "*", exception);
    }

    private void record(Cache cache, String operation, Object key, RuntimeException exception) {
        String cacheName = cache != null ? cache.getName() : "unknown";
        if (cache instanceof InstrumentedCache instrumented) {
            instrumented.recordError();
        }
        meterRegistry.counter("tuition.cache.errors", "cache", cacheName, "operation", operation).increment();
        log.warn("Cache {} failed for cache={} key={}; falling back to database ({})",
                operation, cacheName, key, exception.getMessage());
    }
}
