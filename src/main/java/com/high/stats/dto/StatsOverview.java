package com.high.stats.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StatsOverview {

    private LocalDate date;
    private long uploadCount;
    private long passCount;
    private long rejectCount;
    /** 数据来源：REDIS / DB */
    private String source;
}
