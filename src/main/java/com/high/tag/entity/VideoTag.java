package com.high.tag.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("video_tag")
public class VideoTag {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long videoId;
    private Long tagId;
    private LocalDateTime createTime;
}
