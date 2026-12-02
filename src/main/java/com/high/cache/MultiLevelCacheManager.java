package com.high.cache;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.lang.NonNull;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 多级缓存管理器，为每个缓存名创建 MultiLevelCache 实例
 */
public class MultiLevelCacheManager implements CacheManager{

    private final CacheManager l1CacheManager;  // Caffeine 管理器
    private final CacheManager l2CacheManager;  // Redis 管理器
    private final CacheInvalidationPublisher invalidationPublisher;
    private final ConcurrentHashMap<String, Cache> cacheMap = new ConcurrentHashMap<>();

    public MultiLevelCacheManager(CacheManager l1CacheManager, CacheManager l2CacheManager,
                                  CacheInvalidationPublisher invalidationPublisher) {
        this.l1CacheManager = l1CacheManager;
        this.l2CacheManager = l2CacheManager;
        this.invalidationPublisher = invalidationPublisher;
    }

    @Override
    @NonNull
    public Cache getCache(String name) {
        return cacheMap.computeIfAbsent(name, cacheName -> {
            Cache l1 = l1CacheManager.getCache(cacheName);
            Cache l2 = l2CacheManager.getCache(cacheName);
            if (l1 == null || l2 == null) {
                throw new IllegalArgumentException(
                        String.format("Cache '%s' not found in both cache managers", cacheName));
            }
            return new MultiLevelCache(cacheName, l1, l2, invalidationPublisher);
        });
    }

    @Override
    public Collection<String> getCacheNames() {
        return l1CacheManager.getCacheNames();
    }
}
