package com.high.video.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("video")
public class Video {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;
    private String description;
    private Long categoryId;
    private String bucket;
    private String objectKey;
    private String fileName;
    private String contentType;
    private Long sizeBytes;
    private Integer durationSec;
    private String status;
    private Long uploaderId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
