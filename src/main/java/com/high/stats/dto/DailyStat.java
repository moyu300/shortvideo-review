package com.high.stats.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class DailyStat {

    private LocalDate date;
    private long uploadCount;
    private long passCount;
    private long rejectCount;
}
