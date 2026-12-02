package com.high.review.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("review_task")
public class ReviewTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long videoId;
    private String taskType;
    private String status;
    private Integer attempts;
    private String errorMsg;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
