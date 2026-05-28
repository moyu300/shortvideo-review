package com.high.kafka;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaProducerService {

    private final KafkaTemplate<String, String> kafkaTemplate;

    public CompletableFuture<SendResult<String, String>> send(String topic, String message) {
        log.info("发送消息 -> topic={}, message={}", topic, message);
        return kafkaTemplate.send(topic, message);
    }

    public CompletableFuture<SendResult<String, String>> send(String topic, String key, String message) {
        log.info("发送消息 -> topic={}, key={}, message={}", topic, key, message);
        return kafkaTemplate.send(topic, key, message);
    }
}
