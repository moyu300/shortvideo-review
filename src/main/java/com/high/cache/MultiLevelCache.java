package com.high.cache;

import org.springframework.cache.Cache;
import org.springframework.cache.support.AbstractValueAdaptingCache;
import org.springframework.lang.Nullable;

import java.util.concurrent.Callable;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 多级缓存实现：L1 = Caffeine，L2 = Redis
 * <p>
 * 支持缓存空值（防穿透）、按 key 单飞回源（防击穿），并在失效时通过
 * {@link CacheInvalidationPublisher} 通知其他实例清理 L1（多实例一致性）。
 */
public class MultiLevelCache extends AbstractValueAdaptingCache {

    private static final int LOAD_LOCK_COUNT = 64;

    private final String name;
    private final Cache l1Cache;
    private final Cache l2Cache;
    private final CacheInvalidationPublisher invalidationPublisher;

    /** 按 key 分片，避免回源锁对象无界增长 */
    private final ReentrantLock[] loadLocks = new ReentrantLock[LOAD_LOCK_COUNT];

    public MultiLevelCache(String name, Cache l1Cache, Cache l2Cache,
                           CacheInvalidationPublisher invalidationPublisher) {
        super(true); // 允许缓存空值，用于防止缓存穿透
        this.name = name;
        this.l1Cache = l1Cache;
        this.l2Cache = l2Cache;
        this.invalidationPublisher = invalidationPublisher;
        for (int i = 0; i < LOAD_LOCK_COUNT; i++) {
            loadLocks[i] = new ReentrantLock();
        }
    }

    @Override
    public String getName() {
        return this.name;
    }

    @Override
    public Object getNativeCache() {
        return this;
    }

    /**
     * 核心查找逻辑：先 L1，再 L2，L2 命中后回填 L1。
     * 返回的是「存储值」，缓存空值时返回 NullValue.INSTANCE 而不是 null。
     */
    @Override
    @Nullable
    protected Object lookup(Object key) {
        ValueWrapper wrapper = l1Cache.get(key);
        if (wrapper != null) {
            return toStoreValue(wrapper.get());
        }

        wrapper = l2Cache.get(key);
        if (wrapper != null) {
            Object storeValue = toStoreValue(wrapper.get());
            l1Cache.put(key, storeValue);
            return storeValue;
        }
        return null;
    }

    /**
     * 带加载器的 get：未命中时按 key 加锁回源，避免热点 key 并发穿透。
     */
    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Callable<T> valueLoader) {
        Object storeValue = lookup(key);
        if (storeValue != null) {
            return (T) fromStoreValue(storeValue);
        }

        ReentrantLock lock = lockFor(key);
        lock.lock();
        try {
            storeValue = lookup(key);
            if (storeValue != null) {
                return (T) fromStoreValue(storeValue);
            }

            T value;
            try {
                value = valueLoader.call();
            } catch (Exception e) {
                throw new ValueRetrievalException(key, valueLoader, e);
            }
            doPut(key, value);
            return value;
        } finally {
            lock.unlock();
        }
    }

    /**
     * 写入缓存：同时更新 L1 和 L2。空值也会写入（负数缓存）。
     * 正常回填不广播失效，避免造成广播风暴。
     */
    @Override
    public void put(Object key, @Nullable Object value) {
        doPut(key, value);
    }

    private void doPut(Object key, @Nullable Object value) {
        Object storeValue = toStoreValue(value);
        l2Cache.put(key, storeValue);
        l1Cache.put(key, storeValue);
    }

    /**
     * 删除缓存：先删 L2，再删 L1（防止并发回填脏数据），最后广播给其他实例。
     */
    @Override
    public void evict(Object key) {
        l2Cache.evict(key);
        l1Cache.evict(key);
        invalidationPublisher.keyEvicted(name, key);
    }

    /**
     * 清空所有缓存（谨慎使用），并广播清空事件。
     */
    @Override
    public void clear() {
        l2Cache.clear();
        l1Cache.clear();
        invalidationPublisher.cacheCleared(name);
    }

    @Override
    public <T> T get(Object key, Class<T> type) {
        Object value = fromStoreValue(lookup(key));
        if (value != null && type.isAssignableFrom(value.getClass())) {
            return type.cast(value);
        }
        return null;
    }

    @Override
    public ValueWrapper get(Object key) {
        return toValueWrapper(lookup(key));
    }

    private ReentrantLock lockFor(Object key) {
        return loadLocks[Math.floorMod(key.hashCode(), LOAD_LOCK_COUNT)];
    }
}
