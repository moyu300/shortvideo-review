package com.high.stats.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CategoryStat {

    private Long categoryId;
    private long uploadCount;
    private long passCount;
    private long rejectCount;
}
