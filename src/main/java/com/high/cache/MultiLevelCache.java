package com.high.cache;

import org.springframework.cache.Cache;
import org.springframework.cache.support.AbstractValueAdaptingCache;
import org.springframework.cache.support.NullValue;
import org.springframework.lang.Nullable;
import java.util.concurrent.Callable;

/**
 * 多级缓存实现：L1 = Caffeine，L2 = Redis
 */
public class MultiLevelCache extends AbstractValueAdaptingCache {

    private final String name;
    private final Cache l1Cache;   // 本地缓存 (Caffeine)
    private final Cache l2Cache;   // 分布式缓存 (Redis)

    public MultiLevelCache(String name, Cache l1Cache, Cache l2Cache) {
        super(false); // 不允许缓存 null 值，需要缓存空值可改为 true
        this.name = name;
        this.l1Cache = l1Cache;
        this.l2Cache = l2Cache;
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
     * 核心查找逻辑：先 L1，再 L2，L2 命中后回填 L1
     */
    @Override
    @Nullable
    protected Object lookup(Object key) {
        // 1. 查询 L1 (Caffeine)
        ValueWrapper wrapper = l1Cache.get(key);
        if (wrapper != null) {
            return wrapper.get();
        }

        // 2. 查询 L2 (Redis)
        wrapper = l2Cache.get(key);
        if (wrapper != null) {
            Object value = wrapper.get();
            // 3. 回填 L1
            l1Cache.put(key, value);
            return value;
        }
        return null;
    }

    /**
     * 带加载器的 get 方法（缓存未命中时执行 valueLoader）
     */
    @Override
    @SuppressWarnings("unchecked")
    public <T> T get(Object key, Callable<T> valueLoader) {
        Object value = lookup(key);
        if (value != null) {
            return (T) value;
        }
        try {
            T newValue = valueLoader.call();
            if (newValue != null) {
                put(key, newValue);
            }
            return newValue;
        } catch (Exception e) {
            throw new ValueRetrievalException(key, valueLoader, e);
        }
    }

    /**
     * 写入缓存：同时更新 L1 和 L2。null 值直接跳过（不缓存）。
     */
    @Override
    public void put(Object key, @Nullable Object value) {
        if (value == null) {
            return;
        }
        Object actualValue = toStoreValue(value);
        l2Cache.put(key, actualValue);
        l1Cache.put(key, actualValue);
    }

    /**
     * 删除缓存：先删 L2，再删 L1（防止并发回填脏数据）
     */
    @Override
    public void evict(Object key) {
        // 重要顺序：先 L2，后 L1
        l2Cache.evict(key);
        l1Cache.evict(key);
    }

    /**
     * 清空所有缓存（谨慎使用）
     */
    @Override
    public void clear() {
        l2Cache.clear();
        l1Cache.clear();
    }

    @Override
    public <T> T get(Object key, Class<T> type) {
        Object value = lookup(key);
        if (value != null && type.isAssignableFrom(value.getClass())) {
            return type.cast(value);
        }
        return null;
    }

    @Override
    public ValueWrapper get(Object key) {
        Object value = lookup(key);
        return (value != null) ? toValueWrapper(value) : null;
    }

}
