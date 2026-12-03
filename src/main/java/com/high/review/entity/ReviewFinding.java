package com.high.review.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("review_finding")
public class ReviewFinding {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long videoId;
    private Long recordId;
    private Long tagId;
    private String label;
    private Integer startSec;
    private Integer endSec;
    private Integer confidence;
    private String provider;
    private LocalDateTime createTime;
}
