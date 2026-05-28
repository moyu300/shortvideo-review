package com.high.kafka;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

@Slf4j
@Service
public class KafkaConsumerService {

    private final List<String> receivedMessages = new CopyOnWriteArrayList<>();
    private volatile CountDownLatch latch = new CountDownLatch(1);

    @KafkaListener(topics = "${kafka.test.topic:test-topic}", groupId = "${kafka.test.group:test-group}")
    public void listen(ConsumerRecord<String, String> record) {
        log.info("收到消息 -> topic={}, offset={}, partition={}, message={}",
                record.topic(), record.offset(), record.partition(), record.value());
        receivedMessages.add(record.value());
        latch.countDown();
    }

    public void reset(int expectedMessages) {
        this.latch = new CountDownLatch(expectedMessages);
        this.receivedMessages.clear();
    }

    public CountDownLatch getLatch() {
        return latch;
    }

    public List<String> getReceivedMessages() {
        return receivedMessages;
    }
}
