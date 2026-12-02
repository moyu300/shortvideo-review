package com.high.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.high.cache.CacheInvalidationPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * 通过 Kafka 把缓存失效事件广播给所有实例。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaCacheInvalidationPublisher implements CacheInvalidationPublisher {

    public static final String KEY_TYPE_LONG = "long";
    public static final String KEY_TYPE_STRING = "string";

    private static final String INSTANCE_ID = UUID.randomUUID().toString();

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${cache.invalidate.enabled:true}")
    private boolean enabled;

    @Value("${cache.invalidate.topic:cache-invalidate}")
    private String topic;

    public static String instanceId() {
        return INSTANCE_ID;
    }

    @Override
    public void keyEvicted(String cacheName, Object key) {
        send(cacheName, key instanceof Long ? KEY_TYPE_LONG : KEY_TYPE_STRING,
                String.valueOf(key), false);
    }

    @Override
    public void cacheCleared(String cacheName) {
        send(cacheName, null, null, true);
    }

    private void send(String cacheName, String keyType, String key, boolean allEntries) {
        if (!enabled) {
            return;
        }
        try {
            CacheInvalidationMessage message = new CacheInvalidationMessage();
            message.setCache(cacheName);
            message.setKeyType(keyType);
            message.setKey(key);
            message.setAllEntries(allEntries);
            message.setSource(INSTANCE_ID);

            String payload = objectMapper.writeValueAsString(message);
            String messageKey = cacheName + ":" + (allEntries ? "*" : key);
            kafkaTemplate.send(topic, messageKey, payload).whenComplete((result, ex) -> {
                if (ex != null) {
                    log.warn("缓存失效广播失败: cache={}, key={}", cacheName, key, ex);
                }
            });
        } catch (Exception e) {
            // 广播失败不能影响主流程
            log.warn("缓存失效广播发送异常: cache={}, key={}", cacheName, key, e);
        }
    }
}
