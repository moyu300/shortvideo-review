package com.high;

import com.high.kafka.KafkaConsumerService;
import com.high.kafka.KafkaProducerService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.ActiveProfiles;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kafka 功能验证测试
 * 使用 Embedded Kafka 在内存中启动 broker，无需外部依赖
 */
@SpringBootTest
@ActiveProfiles("test")
@EmbeddedKafka(partitions = 2, topics = {"test-topic"})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class KafkaTest {

    @Autowired
    private KafkaProducerService producer;

    @Autowired
    private KafkaConsumerService consumer;

    @BeforeEach
    void setUp() {
        consumer.reset(1);
    }

    @Test
    @Order(1)
    @DisplayName("1. 发送单条消息并验证消费")
    void testSendAndReceive() throws Exception {
        String message = "Hello Kafka - " + System.currentTimeMillis();

        producer.send("test-topic", message).get(10, TimeUnit.SECONDS);

        boolean received = consumer.getLatch().await(10, TimeUnit.SECONDS);
        assertTrue(received, "应在10秒内收到消息");
        assertTrue(consumer.getReceivedMessages().contains(message),
                "收到的消息应包含发送的内容");
        System.out.println("✓ 单条消息发送/消费验证通过: " + message);
    }

    @Test
    @Order(2)
    @DisplayName("2. 批量发送5条消息并验证全部消费")
    void testSendMultipleMessages() throws Exception {
        int count = 5;
        consumer.reset(count);

        for (int i = 0; i < count; i++) {
            producer.send("test-topic", "Message-" + i);
        }

        boolean received = consumer.getLatch().await(15, TimeUnit.SECONDS);
        assertTrue(received, "应在15秒内收到全部消息");
        assertEquals(count, consumer.getReceivedMessages().size(),
                "应收到全部 " + count + " 条消息");

        for (int i = 0; i < count; i++) {
            assertTrue(consumer.getReceivedMessages().contains("Message-" + i),
                    "应包含 Message-" + i);
        }
        System.out.println("✓ 批量消息(" + count + "条)发送/消费验证通过");
    }

    @Test
    @Order(3)
    @DisplayName("3. 带 Key 的消息发送与消费")
    void testSendWithKey() throws Exception {
        String key = "user-001";
        String message = "Keyed message - " + System.currentTimeMillis();

        producer.send("test-topic", key, message).get(10, TimeUnit.SECONDS);

        boolean received = consumer.getLatch().await(10, TimeUnit.SECONDS);
        assertTrue(received, "应收到带 Key 的消息");
        assertTrue(consumer.getReceivedMessages().contains(message));
        System.out.println("✓ 带 Key 消息发送/消费验证通过: key=" + key);
    }

    @Test
    @Order(4)
    @DisplayName("4. 异步批量发送消息")
    void testAsyncBatchSend() throws Exception {
        int count = 10;
        consumer.reset(count);

        @SuppressWarnings("unchecked")
        CompletableFuture<Void>[] futures = new CompletableFuture[count];
        for (int i = 0; i < count; i++) {
            final int index = i;
            futures[i] = producer.send("test-topic", "Async-Msg-" + index)
                    .thenAccept(result -> System.out.println("  异步完成: offset="
                            + result.getRecordMetadata().offset()));
        }

        CompletableFuture.allOf(futures).get(15, TimeUnit.SECONDS);
        boolean received = consumer.getLatch().await(15, TimeUnit.SECONDS);

        assertTrue(received, "应收到全部异步消息");
        assertEquals(count, consumer.getReceivedMessages().size());
        System.out.println("✓ 异步批量发送验证通过 (" + count + "条)");
    }

    @Test
    @Order(5)
    @DisplayName("5. 并发消息发送压力测试")
    void testConcurrentSend() throws Exception {
        int threadCount = 5;
        int messagesPerThread = 20;
        int totalMessages = threadCount * messagesPerThread;
        consumer.reset(totalMessages);

        Thread[] threads = new Thread[threadCount];
        for (int t = 0; t < threadCount; t++) {
            final int threadId = t;
            threads[t] = new Thread(() -> {
                for (int i = 0; i < messagesPerThread; i++) {
                    producer.send("test-topic", "T" + threadId + "-M" + i);
                }
            });
        }

        long start = System.currentTimeMillis();
        for (Thread thread : threads) {
            thread.start();
        }
        for (Thread thread : threads) {
            thread.join();
        }

        boolean received = consumer.getLatch().await(30, TimeUnit.SECONDS);
        long elapsed = System.currentTimeMillis() - start;

        System.out.println("  发送耗时: " + elapsed + "ms");
        System.out.println("  收到消息数: " + consumer.getReceivedMessages().size());

        assertTrue(received, "应收到全部 " + totalMessages + " 条消息");
        assertEquals(totalMessages, consumer.getReceivedMessages().size(),
                "消息数量应匹配");
        System.out.println("✓ 并发发送压测通过: " + threadCount + "线程 x "
                + messagesPerThread + "条 = " + totalMessages + "条, 耗时" + elapsed + "ms");
    }

    @Test
    @Order(6)
    @DisplayName("6. 高吞吐量压测（1000条消息）")
    void testHighThroughput() throws Exception {
        int total = 1000;
        consumer.reset(total);

        long start = System.currentTimeMillis();

        for (int i = 0; i < total; i++) {
            producer.send("test-topic", "Perf-Msg-" + i);
        }

        long sendElapsed = System.currentTimeMillis() - start;
        boolean received = consumer.getLatch().await(30, TimeUnit.SECONDS);
        long totalElapsed = System.currentTimeMillis() - start;

        System.out.println("  发送耗时: " + sendElapsed + "ms ("
                + (total * 1000L / Math.max(sendElapsed, 1)) + " msg/s)");
        System.out.println("  端到端耗时: " + totalElapsed + "ms");

        assertTrue(received, "应收到全部 " + total + " 条消息");
        assertEquals(total, consumer.getReceivedMessages().size());
        System.out.println("✓ 高吞吐量压测通过: " + total + "条消息, 吞吐 "
                + (total * 1000L / Math.max(sendElapsed, 1)) + " msg/s");
    }
}
