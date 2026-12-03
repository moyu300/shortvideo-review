package com.high.review.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("review_record")
public class ReviewRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long videoId;
    private String reviewType;
    private String result;
    private String reason;
    private String riskTags;
    private Long reviewerId;
    private LocalDateTime createTime;
}
