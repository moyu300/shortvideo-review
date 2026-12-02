package com.high.cache;

/**
 * 缓存失效广播：某个实例清掉缓存后，通知其他实例清理各自的 L1。
 */
public interface CacheInvalidationPublisher {

    void keyEvicted(String cacheName, Object key);

    void cacheCleared(String cacheName);
}
