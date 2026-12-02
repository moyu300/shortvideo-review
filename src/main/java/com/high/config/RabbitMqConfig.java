package com.high.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 视频转码 / 审核链路的 RabbitMQ 拓扑。
 */
@EnableRabbit
@Configuration
public class RabbitMqConfig {

    public static final String VIDEO_EXCHANGE = "video.exchange";
    public static final String VIDEO_TRANSCODE_QUEUE = "video.transcode.queue";
    public static final String VIDEO_REVIEW_QUEUE = "video.review.queue";
    public static final String VIDEO_DLX = "video.dlx";
    public static final String VIDEO_DLQ = "video.dlq";

    public static final String ROUTING_TRANSCODE = "video.transcode";
    public static final String ROUTING_REVIEW = "video.review";
    public static final String ROUTING_DEAD = "video.dead";

    @Bean
    public TopicExchange videoExchange() {
        return new TopicExchange(VIDEO_EXCHANGE);
    }

    @Bean
    public DirectExchange videoDeadLetterExchange() {
        return new DirectExchange(VIDEO_DLX);
    }

    @Bean
    public Queue videoTranscodeQueue() {
        return QueueBuilder.durable(VIDEO_TRANSCODE_QUEUE)
                .deadLetterExchange(VIDEO_DLX)
                .deadLetterRoutingKey(ROUTING_DEAD)
                .build();
    }

    @Bean
    public Queue videoReviewQueue() {
        return QueueBuilder.durable(VIDEO_REVIEW_QUEUE)
                .deadLetterExchange(VIDEO_DLX)
                .deadLetterRoutingKey(ROUTING_DEAD)
                .build();
    }

    @Bean
    public Queue videoDeadLetterQueue() {
        return QueueBuilder.durable(VIDEO_DLQ).build();
    }

    @Bean
    public Binding transcodeBinding() {
        return BindingBuilder.bind(videoTranscodeQueue())
                .to(videoExchange())
                .with(ROUTING_TRANSCODE);
    }

    @Bean
    public Binding reviewBinding() {
        return BindingBuilder.bind(videoReviewQueue())
                .to(videoExchange())
                .with(ROUTING_REVIEW);
    }

    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(videoDeadLetterQueue())
                .to(videoDeadLetterExchange())
                .with(ROUTING_DEAD);
    }
}
