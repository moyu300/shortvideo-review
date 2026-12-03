package com.high.tag.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tag")
public class Tag {

    public static final String TYPE_CONTENT = "CONTENT";
    public static final String TYPE_RISK = "RISK";

    @TableId(type = IdType.AUTO)
    private Long id;

    private String type;
    private String groupCode;
    private String name;
    private String severity;
    private Integer status;
    private Integer sort;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
