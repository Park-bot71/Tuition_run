package com.tuitionmanagement.app.cache;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.cache.Cache;

import java.util.concurrent.Callable;
import java.util.concurrent.atomic.LongAdder;

public class InstrumentedCache implements Cache {

    private final Cache delegate;
    private final MeterRegistry meterRegistry;
    private final LongAdder hits = new LongAdder();
    private final LongAdder misses = new LongAdder();
    private final LongAdder errors = new LongAdder();

    public InstrumentedCache(Cache delegate, MeterRegistry meterRegistry) {
        this.delegate = delegate;
        this.meterRegistry = meterRegistry;
    }

    @Override
    public String getName() {
        return delegate.getName();
    }

    @Override
    public Object getNativeCache() {
        return delegate.getNativeCache();
    }

    @Override
    public ValueWrapper get(Object key) {
        ValueWrapper value = delegate.get(key);
        recordLookup(value != null);
        return value;
    }

    @Override
    public <T> T get(Object key, Class<T> type) {
        T value = delegate.get(key, type);
        recordLookup(value != null);
        return value;
    }

    @Override
    public <T> T get(Object key, Callable<T> valueLoader) {
        ValueWrapper existing = delegate.get(key);
        if (existing != null) {
            recordLookup(true);
            @SuppressWarnings("unchecked")
            T cached = (T) existing.get();
            return cached;
        }
        recordLookup(false);
        return delegate.get(key, valueLoader);
    }

    @Override
    public void put(Object key, Object value) {
        delegate.put(key, value);
    }

    @Override
    public ValueWrapper putIfAbsent(Object key, Object value) {
        return delegate.putIfAbsent(key, value);
    }

    @Override
    public void evict(Object key) {
        delegate.evict(key);
    }

    @Override
    public boolean evictIfPresent(Object key) {
        return delegate.evictIfPresent(key);
    }

    @Override
    public void clear() {
        delegate.clear();
    }

    @Override
    public boolean invalidate() {
        return delegate.invalidate();
    }

    public void recordError() {
        errors.increment();
    }

    public long getHits() {
        return hits.sum();
    }

    public long getMisses() {
        return misses.sum();
    }

    public long getErrors() {
        return errors.sum();
    }

    private void recordLookup(boolean hit) {
        if (hit) {
            hits.increment();
            meterRegistry.counter("tuition.cache.requests", "cache", getName(), "result", "hit").increment();
        } else {
            misses.increment();
            meterRegistry.counter("tuition.cache.requests", "cache", getName(), "result", "miss").increment();
        }
    }
}
