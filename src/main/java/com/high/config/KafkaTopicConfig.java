package com.high.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * 缓存失效广播所需的 topic。关闭失效广播时不创建。
 */
@Configuration
@ConditionalOnProperty(name = "cache.invalidate.enabled", havingValue = "true", matchIfMissing = true)
public class KafkaTopicConfig {

    @Bean
    public NewTopic cacheInvalidateTopic(
            @Value("${cache.invalidate.topic:cache-invalidate}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }
}
