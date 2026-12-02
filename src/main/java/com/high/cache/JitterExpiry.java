package com.high.cache;

import com.github.benmanes.caffeine.cache.Expiry;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * Caffeine 逐条过期策略：在基础 TTL 上叠加 ±jitterRatio 的随机抖动，
 * 避免大量 key 在同一时刻集中过期（缓存雪崩）。
 */
public class JitterExpiry implements Expiry<Object, Object> {

    private final long baseNanos;
    private final double jitterRatio;

    public JitterExpiry(long base, TimeUnit unit, double jitterRatio) {
        this.baseNanos = unit.toNanos(base);
        this.jitterRatio = jitterRatio;
    }

    @Override
    public long expireAfterCreate(Object key, Object value, long currentTime) {
        return jittered();
    }

    @Override
    public long expireAfterUpdate(Object key, Object value, long currentTime, long currentDuration) {
        return jittered();
    }

    @Override
    public long expireAfterRead(Object key, Object value, long currentTime, long currentDuration) {
        return currentDuration;
    }

    private long jittered() {
        double factor = 1.0 + ThreadLocalRandom.current().nextDouble(-jitterRatio, jitterRatio);
        return Math.max(1L, (long) (baseNanos * factor));
    }
}
