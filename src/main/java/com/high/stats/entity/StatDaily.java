package com.high.stats.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("stat_daily")
public class StatDaily {

    @TableId(type = IdType.AUTO)
    private Long id;

    private LocalDate statDate;
    private Long categoryId;
    private Integer uploadCount;
    private Integer passCount;
    private Integer rejectCount;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
