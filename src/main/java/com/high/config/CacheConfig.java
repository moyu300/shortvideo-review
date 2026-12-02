package com.high.config;

import com.high.cache.CacheInvalidationPublisher;
import com.high.cache.JitterExpiry;
import com.high.cache.MultiLevelCacheManager;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Configuration
@EnableCaching
public class CacheConfig {

    /**
     * L1: Caffeine 本地缓存管理器
     */
    @Bean("caffeineCacheManager")
    public CacheManager caffeineCacheManager() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        cacheManager.setAllowNullValues(true);          // 允许缓存空值，防止穿透
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(10000)                     // 最大缓存条目数
                .expireAfter(new JitterExpiry(30, TimeUnit.SECONDS, 0.2)) // 30s ±20% 抖动
                .recordStats());                        // 开启命中率统计
        return cacheManager;
    }

    /**
     * L2: Redis 分布式缓存管理器
     */
    @Bean("redisCacheManager")
    public CacheManager redisCacheManager(RedisConnectionFactory connectionFactory) {
        // 默认的 GenericJackson2JsonRedisSerializer 用的是裸 ObjectMapper，
        // 没注册 JavaTimeModule，序列化 LocalDateTime 会直接抛异常。
        // 这里补上，并让时间按 ISO-8601 字符串写，方便在 redis-cli 里直接看。
        GenericJackson2JsonRedisSerializer valueSerializer = new GenericJackson2JsonRedisSerializer()
                .configure(mapper -> {
                    mapper.registerModule(new JavaTimeModule());
                    mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
                });

        RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(5))        // 全局 TTL 5分钟
                .serializeKeysWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer())
                )
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(valueSerializer)
                );

        // 不同缓存使用不同 TTL，避免大量 key 同时过期（缓存雪崩）
        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(config)
                .withInitialCacheConfigurations(Map.of(
                        "order", config.entryTtl(Duration.ofMinutes(5)),
                        "order:no", config.entryTtl(Duration.ofMinutes(6)),
                        "order:user", config.entryTtl(Duration.ofMinutes(4))
                ))
                .build();
    }

    /**
     * 多级缓存管理器（组合 L1 和 L2）
     */
    @Primary  // 默认的 CacheManager
    @Bean("multiLevelCacheManager")
    public CacheManager multiLevelCacheManager(
            @Qualifier("caffeineCacheManager") CacheManager caffeineCacheManager,
            @Qualifier("redisCacheManager") CacheManager redisCacheManager,
            CacheInvalidationPublisher invalidationPublisher) {
        return new MultiLevelCacheManager(caffeineCacheManager, redisCacheManager, invalidationPublisher);
    }
}
