package com.tuitionmanagement.app.cache;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class InstrumentedCacheManager implements CacheManager {

    private final CacheManager delegate;
    private final MeterRegistry meterRegistry;
    private final String backendType;
    private final Map<String, InstrumentedCache> caches = new ConcurrentHashMap<>();

    public InstrumentedCacheManager(CacheManager delegate, MeterRegistry meterRegistry, String backendType) {
        this.delegate = delegate;
        this.meterRegistry = meterRegistry;
        this.backendType = backendType;
    }

    public String getBackendType() {
        return backendType;
    }

    @Override
    public Cache getCache(String name) {
        return caches.computeIfAbsent(name, cacheName -> {
            Cache raw = delegate.getCache(cacheName);
            return raw == null ? null : new InstrumentedCache(raw, meterRegistry);
        });
    }

    @Override
    public Collection<String> getCacheNames() {
        return delegate.getCacheNames();
    }

    public Map<String, CacheEntryStats> snapshotStats() {
        Map<String, CacheEntryStats> result = new LinkedHashMap<>();
        caches.forEach((name, cache) -> {
            long h = cache.getHits();
            long m = cache.getMisses();
            long total = h + m;
            double hitRate = total == 0 ? 0.0 : (h * 100.0) / total;
            result.put(name, new CacheEntryStats(h, m, cache.getErrors(), Math.round(hitRate * 100.0) / 100.0));
        });
        return result;
    }

    public void clearAll() {
        for (String name : getCacheNames()) {
            Cache cache = getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
    }

    public record CacheEntryStats(long hits, long misses, long errors, double hitRatePercent) {
    }
}
