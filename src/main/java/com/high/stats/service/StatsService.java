package com.high.stats.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.high.stats.dto.CategoryStat;
import com.high.stats.dto.DailyStat;
import com.high.stats.dto.StatsOverview;
import com.high.stats.entity.StatDaily;
import com.high.stats.mapper.StatDailyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 统计数据：事件发生时写 Redis 计数器，查询优先读 Redis，定时/手动落库到 stat_daily。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StatsService {

    static final long TOTAL_CATEGORY_ID = 0L;
    private static final Duration COUNTER_TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;
    private final StatDailyMapper statDailyMapper;

    public void incrementUpload(Long categoryId) {
        increment(categoryId, "upload");
    }

    public void incrementPass(Long categoryId) {
        increment(categoryId, "pass");
    }

    public void incrementReject(Long categoryId) {
        increment(categoryId, "reject");
    }

    private void increment(Long categoryId, String metric) {
        long id = categoryId == null ? TOTAL_CATEGORY_ID : categoryId;
        String key = key(LocalDate.now());
        try {
            redisTemplate.opsForHash().increment(key, id + ":" + metric, 1);
            if (id != TOTAL_CATEGORY_ID) {
                redisTemplate.opsForHash().increment(key, TOTAL_CATEGORY_ID + ":" + metric, 1);
            }
            redisTemplate.expire(key, COUNTER_TTL);
        } catch (Exception e) {
            log.warn("写入统计计数失败: categoryId={}, metric={}", categoryId, metric, e);
        }
    }

    public StatsOverview overview(LocalDate date) {
        Map<Object, Object> entries = readHash(date);
        if (!entries.isEmpty()) {
            return StatsOverview.builder()
                    .date(date)
                    .uploadCount(number(entries, TOTAL_CATEGORY_ID + ":upload"))
                    .passCount(number(entries, TOTAL_CATEGORY_ID + ":pass"))
                    .rejectCount(number(entries, TOTAL_CATEGORY_ID + ":reject"))
                    .source("REDIS")
                    .build();
        }

        StatDaily row = statDailyMapper.selectOne(new LambdaQueryWrapper<StatDaily>()
                .eq(StatDaily::getStatDate, date)
                .eq(StatDaily::getCategoryId, TOTAL_CATEGORY_ID));
        return StatsOverview.builder()
                .date(date)
                .uploadCount(row == null ? 0 : safe(row.getUploadCount()))
                .passCount(row == null ? 0 : safe(row.getPassCount()))
                .rejectCount(row == null ? 0 : safe(row.getRejectCount()))
                .source("DB")
                .build();
    }

    public List<CategoryStat> byCategory(LocalDate date) {
        Map<Object, Object> entries = readHash(date);
        if (!entries.isEmpty()) {
            Map<Long, CategoryStat> stats = new TreeMap<>();
            for (Map.Entry<Object, Object> entry : entries.entrySet()) {
                Field field = parseField(entry.getKey());
                if (field == null || field.categoryId() == TOTAL_CATEGORY_ID) {
                    continue;
                }
                CategoryStat stat = stats.computeIfAbsent(field.categoryId(),
                        id -> new CategoryStat(id, 0, 0, 0));
                apply(stat, field.metric(), parseLong(entry.getValue()));
            }
            return new ArrayList<>(stats.values());
        }

        List<StatDaily> rows = statDailyMapper.selectList(new LambdaQueryWrapper<StatDaily>()
                .eq(StatDaily::getStatDate, date)
                .ne(StatDaily::getCategoryId, TOTAL_CATEGORY_ID)
                .orderByAsc(StatDaily::getCategoryId));
        return rows.stream()
                .map(row -> new CategoryStat(row.getCategoryId(),
                        safe(row.getUploadCount()), safe(row.getPassCount()), safe(row.getRejectCount())))
                .toList();
    }

    public List<DailyStat> trend(LocalDate start, LocalDate end) {
        return statDailyMapper.selectList(new LambdaQueryWrapper<StatDaily>()
                        .eq(StatDaily::getCategoryId, TOTAL_CATEGORY_ID)
                        .between(StatDaily::getStatDate, start, end)
                        .orderByAsc(StatDaily::getStatDate))
                .stream()
                .map(row -> new DailyStat(row.getStatDate(),
                        safe(row.getUploadCount()), safe(row.getPassCount()), safe(row.getRejectCount())))
                .toList();
    }

    /**
     * 把某天的 Redis 计数器落库到 stat_daily。
     */
    public int flushDate(LocalDate date) {
        Map<Object, Object> entries = readHash(date);
        if (entries.isEmpty()) {
            return 0;
        }

        Map<Long, StatDaily> rows = new TreeMap<>();
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            Field field = parseField(entry.getKey());
            if (field == null) {
                continue;
            }
            StatDaily row = rows.computeIfAbsent(field.categoryId(), id -> {
                StatDaily created = new StatDaily();
                created.setStatDate(date);
                created.setCategoryId(id);
                created.setUploadCount(0);
                created.setPassCount(0);
                created.setRejectCount(0);
                return created;
            });
            apply(row, field.metric(), parseLong(entry.getValue()));
        }

        for (StatDaily row : rows.values()) {
            statDailyMapper.upsert(row);
        }
        log.info("统计落库: date={}, rows={}", date, rows.size());
        return rows.size();
    }

    public int flushToday() {
        LocalDate today = LocalDate.now();
        int rows = flushDate(today);

        LocalDate yesterday = today.minusDays(1);
        String yesterdayKey = key(yesterday);
        try {
            if (Boolean.TRUE.equals(redisTemplate.hasKey(yesterdayKey))) {
                rows += flushDate(yesterday);
                redisTemplate.delete(yesterdayKey);
            }
        } catch (Exception e) {
            log.warn("处理昨日统计缓存失败: date={}", yesterday, e);
        }
        return rows;
    }

    private Map<Object, Object> readHash(LocalDate date) {
        try {
            return redisTemplate.opsForHash().entries(key(date));
        } catch (Exception e) {
            log.warn("读取统计缓存失败: date={}", date, e);
            return Map.of();
        }
    }

    private void apply(CategoryStat stat, String metric, long value) {
        switch (metric) {
            case "upload" -> stat.setUploadCount(value);
            case "pass" -> stat.setPassCount(value);
            case "reject" -> stat.setRejectCount(value);
            default -> {
            }
        }
    }

    private void apply(StatDaily stat, String metric, long value) {
        switch (metric) {
            case "upload" -> stat.setUploadCount((int) value);
            case "pass" -> stat.setPassCount((int) value);
            case "reject" -> stat.setRejectCount((int) value);
            default -> {
            }
        }
    }

    private Field parseField(Object key) {
        String[] parts = String.valueOf(key).split(":");
        if (parts.length != 2) {
            return null;
        }
        try {
            return new Field(Long.parseLong(parts[0]), parts[1]);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private long number(Map<Object, Object> entries, String field) {
        return parseLong(entries.get(field));
    }

    private long parseLong(Object value) {
        if (value == null) {
            return 0;
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int safe(Integer value) {
        return value == null ? 0 : value;
    }

    private String key(LocalDate date) {
        return "stat:" + date.format(DateTimeFormatter.BASIC_ISO_DATE);
    }

    private record Field(long categoryId, String metric) {
    }
}
