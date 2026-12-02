package com.high.stats.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时把 Redis 统计计数落库。测试环境通过 video.stats.flush-enabled=false 关闭。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "video.stats.flush-enabled", havingValue = "true", matchIfMissing = true)
public class StatsFlushJob {

    private final StatsService statsService;

    @Scheduled(fixedDelayString = "${video.stats.flush-interval-ms:60000}")
    public void flush() {
        try {
            int rows = statsService.flushToday();
            if (rows > 0) {
                log.info("统计缓存落库完成: rows={}", rows);
            }
        } catch (Exception e) {
            log.warn("统计缓存落库失败", e);
        }
    }
}
