package com.high.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * 接收其他实例的缓存失效广播，只清理本实例的 L1。
 * <p>
 * 每个实例使用唯一 groupId，保证广播消息被所有实例消费到。
 */
@Slf4j
@Component
public class CacheInvalidationListener {

    private final ObjectMapper objectMapper;
    private final CacheManager caffeineCacheManager;

    public CacheInvalidationListener(ObjectMapper objectMapper,
                                     @Qualifier("caffeineCacheManager") CacheManager caffeineCacheManager) {
        this.objectMapper = objectMapper;
        this.caffeineCacheManager = caffeineCacheManager;
    }

    @KafkaListener(
            topics = "${cache.invalidate.topic:cache-invalidate}",
            groupId = "${cache.invalidate.group:cache-invalidate-group}-${random.uuid}",
            autoStartup = "${cache.invalidate.enabled:true}"
    )
    public void onMessage(String payload) {
        try {
            CacheInvalidationMessage message =
                    objectMapper.readValue(payload, CacheInvalidationMessage.class);

            if (KafkaCacheInvalidationPublisher.instanceId().equals(message.getSource())) {
                return; // 自己发的消息，本地已经处理过
            }

            Cache cache = caffeineCacheManager.getCache(message.getCache());
            if (cache == null) {
                return;
            }

            if (message.isAllEntries()) {
                cache.clear();
                log.info("收到缓存清空广播: cache={}", message.getCache());
            } else {
                Object key = KafkaCacheInvalidationPublisher.KEY_TYPE_LONG.equals(message.getKeyType())
                        ? Long.valueOf(message.getKey())
                        : message.getKey();
                cache.evict(key);
                log.info("收到缓存失效广播: cache={}, key={}", message.getCache(), key);
            }
        } catch (Exception e) {
            log.warn("处理缓存失效广播失败: {}", payload, e);
        }
    }
}
