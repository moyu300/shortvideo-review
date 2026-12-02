package com.high;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.high.entity.Order;
import com.high.kafka.CacheInvalidationMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证 Kafka 缓存失效广播：其他实例发出的失效消息能清掉本实例的 L1。
 */
@SpringBootTest
@ActiveProfiles("test")
@EmbeddedKafka(partitions = 2, topics = {"test-topic", "cache-invalidate"})
@TestPropertySource(properties = {
        "cache.invalidate.enabled=true",
        "cache.invalidate.topic=cache-invalidate"
})
class CacheInvalidationTest {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    @Qualifier("caffeineCacheManager")
    private CacheManager caffeineCacheManager;

    private Cache l1OrderCache;

    @BeforeEach
    void setUp() {
        l1OrderCache = caffeineCacheManager.getCache("order");
        assertNotNull(l1OrderCache);
        l1OrderCache.clear();
    }

    @Test
    @DisplayName("收到失效广播后清掉本实例 L1")
    void testEvictL1OnBroadcast() throws Exception {
        l1OrderCache.put(42L, new Order());
        assertNotNull(l1OrderCache.get(42L));

        publish("order", "long", "42", false, "other-instance");

        awaitTrue(() -> l1OrderCache.get(42L) == null, Duration.ofSeconds(5));
        assertNull(l1OrderCache.get(42L), "L1 应被广播失效");
    }

    @Test
    @DisplayName("收到清空广播后清空本实例 L1")
    void testClearL1OnBroadcast() throws Exception {
        l1OrderCache.put(1L, new Order());
        l1OrderCache.put(2L, new Order());

        publish("order", null, null, true, "other-instance");

        awaitTrue(() -> l1OrderCache.get(1L) == null && l1OrderCache.get(2L) == null,
                Duration.ofSeconds(5));
    }

    private void publish(String cache, String keyType, String key, boolean allEntries, String source)
            throws Exception {
        CacheInvalidationMessage message = new CacheInvalidationMessage();
        message.setCache(cache);
        message.setKeyType(keyType);
        message.setKey(key);
        message.setAllEntries(allEntries);
        message.setSource(source);

        String messageKey = cache + ":" + (key == null ? "*" : key);
        kafkaTemplate.send("cache-invalidate", messageKey,
                objectMapper.writeValueAsString(message)).get();
    }

    private void awaitTrue(BooleanSupplier condition, Duration timeout) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
        fail("等待条件超时: " + timeout);
    }
}
