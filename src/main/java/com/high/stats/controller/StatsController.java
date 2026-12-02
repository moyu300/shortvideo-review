package com.high.stats.controller;

import com.high.common.Result;
import com.high.stats.dto.CategoryStat;
import com.high.stats.dto.DailyStat;
import com.high.stats.dto.StatsOverview;
import com.high.stats.service.StatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@Tag(name = "数据统计")
@RestController
@RequestMapping("/admin/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    @Operation(summary = "统计概览（优先 Redis）")
    @GetMapping("/overview")
    public Result<StatsOverview> overview(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.success("success", statsService.overview(date == null ? LocalDate.now() : date));
    }

    @Operation(summary = "按分类统计（优先 Redis）")
    @GetMapping("/category")
    public Result<List<CategoryStat>> category(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return Result.success("success", statsService.byCategory(date == null ? LocalDate.now() : date));
    }

    @Operation(summary = "按日趋势（stat_daily）")
    @GetMapping("/trend")
    public Result<List<DailyStat>> trend(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return Result.success("success", statsService.trend(start, end));
    }

    @Operation(summary = "手动触发统计落库")
    @PostMapping("/flush")
    public Result<Integer> flush() {
        return Result.success("success", statsService.flushToday());
    }
}
