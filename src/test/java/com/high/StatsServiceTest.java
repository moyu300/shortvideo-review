package com.high;

import com.high.stats.dto.CategoryStat;
import com.high.stats.dto.StatsOverview;
import com.high.stats.entity.StatDaily;
import com.high.stats.mapper.StatDailyMapper;
import com.high.stats.service.StatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StatsServiceTest {

    private static final LocalDate TODAY = LocalDate.now();
    private static final String KEY = "stat:" + TODAY.format(DateTimeFormatter.BASIC_ISO_DATE);

    private StringRedisTemplate redisTemplate;
    private HashOperations<String, Object, Object> hashOps;
    private StatDailyMapper statDailyMapper;
    private StatsService statsService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        hashOps = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOps);
        statDailyMapper = mock(StatDailyMapper.class);
        statsService = new StatsService(redisTemplate, statDailyMapper);
    }

    @Test
    @DisplayName("上传事件：分类和总计各加 1")
    void incrementUploadCountsCategoryAndTotal() {
        statsService.incrementUpload(5L);

        verify(hashOps).increment(KEY, "5:upload", 1);
        verify(hashOps).increment(KEY, "0:upload", 1);
        verify(redisTemplate).expire(eq(KEY), eq(Duration.ofDays(7)));
    }

    @Test
    @DisplayName("概览：优先读 Redis")
    void overviewReadsRedisFirst() {
        Map<Object, Object> entries = new HashMap<>();
        entries.put("0:upload", "10");
        entries.put("0:pass", "7");
        entries.put("0:reject", "3");
        when(hashOps.entries(KEY)).thenReturn(entries);

        StatsOverview overview = statsService.overview(TODAY);

        assertEquals(10, overview.getUploadCount());
        assertEquals(7, overview.getPassCount());
        assertEquals(3, overview.getRejectCount());
        assertEquals("REDIS", overview.getSource());
        verifyNoInteractions(statDailyMapper);
    }

    @Test
    @DisplayName("概览：Redis 为空时回源 DB")
    void overviewFallsBackToDb() {
        when(hashOps.entries(KEY)).thenReturn(Map.of());
        StatDaily row = new StatDaily();
        row.setUploadCount(4);
        row.setPassCount(3);
        row.setRejectCount(1);
        when(statDailyMapper.selectOne(any())).thenReturn(row);

        StatsOverview overview = statsService.overview(TODAY);

        assertEquals(4, overview.getUploadCount());
        assertEquals(3, overview.getPassCount());
        assertEquals(1, overview.getRejectCount());
        assertEquals("DB", overview.getSource());
    }

    @Test
    @DisplayName("分类统计：排除总计行")
    void byCategoryExcludesTotal() {
        Map<Object, Object> entries = new HashMap<>();
        entries.put("0:upload", "6");
        entries.put("1:upload", "4");
        entries.put("1:pass", "3");
        entries.put("2:reject", "2");
        when(hashOps.entries(KEY)).thenReturn(entries);

        List<CategoryStat> stats = statsService.byCategory(TODAY);

        assertEquals(2, stats.size());
        assertEquals(1L, stats.get(0).getCategoryId());
        assertEquals(4, stats.get(0).getUploadCount());
        assertEquals(3, stats.get(0).getPassCount());
        assertEquals(2L, stats.get(1).getCategoryId());
        assertEquals(2, stats.get(1).getRejectCount());
    }

    @Test
    @DisplayName("落库：按分类拆成多行 upsert")
    void flushDateUpsertsRows() {
        Map<Object, Object> entries = new HashMap<>();
        entries.put("0:upload", "10");
        entries.put("1:upload", "4");
        entries.put("1:pass", "3");
        when(hashOps.entries(KEY)).thenReturn(entries);

        int rows = statsService.flushDate(TODAY);

        assertEquals(2, rows);
        ArgumentCaptor<StatDaily> captor = ArgumentCaptor.forClass(StatDaily.class);
        verify(statDailyMapper, times(2)).upsert(captor.capture());

        StatDaily total = captor.getAllValues().stream()
                .filter(row -> row.getCategoryId() == 0L)
                .findFirst()
                .orElseThrow();
        assertEquals(10, total.getUploadCount());

        StatDaily category = captor.getAllValues().stream()
                .filter(row -> row.getCategoryId() == 1L)
                .findFirst()
                .orElseThrow();
        assertEquals(4, category.getUploadCount());
        assertEquals(3, category.getPassCount());
    }
}
