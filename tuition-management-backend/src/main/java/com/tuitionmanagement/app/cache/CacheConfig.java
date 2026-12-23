package com.tuitionmanagement.app.cache;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tuitionmanagement.app.dto.student.StudentDashboardSummaryResponse;
import com.tuitionmanagement.app.dto.teacher.ClassStatsResponse;
import com.tuitionmanagement.app.dto.teacher.DashboardStatsResponse;
import com.tuitionmanagement.app.dto.teacher.StudentManagementResponse;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.support.NoOpCacheManager;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Configuration
@EnableCaching
@RequiredArgsConstructor
public class CacheConfig implements CachingConfigurer {

    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final ObjectProvider<RedisConnectionFactory> redisConnectionFactoryProvider;

    @Value("${app.cache.backend:simple}")
    private String cacheBackend;

    @Bean
    @Override
    public CacheManager cacheManager() {
        if ("none".equalsIgnoreCase(cacheBackend)) {
            return new InstrumentedCacheManager(new NoOpCacheManager(), meterRegistry, "none");
        }
        RedisConnectionFactory connectionFactory = redisConnectionFactoryProvider.getIfAvailable();
        if ("redis".equalsIgnoreCase(cacheBackend) && connectionFactory != null) {
            return new InstrumentedCacheManager(buildRedisCacheManager(connectionFactory), meterRegistry, "redis");
        }
        ConcurrentMapCacheManager fallback = new ConcurrentMapCacheManager(
                CacheNames.TEACHER_DASHBOARD_STATS,
                CacheNames.TEACHER_CLASS_STATS,
                CacheNames.TEACHER_CLASS_ROSTER,
                CacheNames.STUDENT_DASHBOARD_SUMMARY,
                CacheNames.SCHOOL_CLASSES
        );
        return new InstrumentedCacheManager(fallback, meterRegistry, "in-memory");
    }

    @Bean
    @Override
    public CacheErrorHandler errorHandler() {
        return new ResilientCacheErrorHandler(meterRegistry);
    }

    private RedisCacheManager buildRedisCacheManager(RedisConnectionFactory connectionFactory) {
        RedisCacheConfiguration baseConfig = RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith("tuition:v1:")
                .disableCachingNullValues()
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()));

        JavaType rosterType = objectMapper.getTypeFactory()
                .constructCollectionType(List.class, StudentManagementResponse.class);

        Map<String, RedisCacheConfiguration> perCache = new HashMap<>();
        perCache.put(CacheNames.TEACHER_DASHBOARD_STATS, jsonConfig(baseConfig, Duration.ofMinutes(5), DashboardStatsResponse.class));
        perCache.put(CacheNames.TEACHER_CLASS_STATS, jsonConfig(baseConfig, Duration.ofMinutes(5), ClassStatsResponse.class));
        perCache.put(CacheNames.TEACHER_CLASS_ROSTER, jsonListConfig(baseConfig, Duration.ofMinutes(2), rosterType));
        perCache.put(CacheNames.STUDENT_DASHBOARD_SUMMARY, jsonConfig(baseConfig, Duration.ofMinutes(3), StudentDashboardSummaryResponse.class));
        perCache.put(CacheNames.SCHOOL_CLASSES, jsonConfig(baseConfig, Duration.ofMinutes(30), SchoolClassInfo.class));

        RedisCacheManager manager = RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(baseConfig.entryTtl(Duration.ofMinutes(2)))
                .withInitialCacheConfigurations(perCache)
                .build();
        manager.initializeCaches();
        manager.afterPropertiesSet();
        return manager;
    }

    private <T> RedisCacheConfiguration jsonConfig(RedisCacheConfiguration base, Duration ttl, Class<T> type) {
        return base.entryTtl(ttl)
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(
                        new TypedJsonRedisSerializer<>(objectMapper, type)));
    }

    private RedisCacheConfiguration jsonListConfig(RedisCacheConfiguration base, Duration ttl, JavaType listType) {
        return base.entryTtl(ttl)
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(
                        new TypedJsonRedisSerializer<>(objectMapper, listType)));
    }
}
