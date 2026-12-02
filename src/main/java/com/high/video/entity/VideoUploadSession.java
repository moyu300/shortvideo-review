package com.high.video.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("video_upload_session")
public class VideoUploadSession {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String uploadId;
    private Long videoId;
    private String fileName;
    private Long sizeBytes;
    private Integer chunkSize;
    private Integer totalParts;
    /** 已上传分片及 ETag，JSON 数组 */
    private String uploadedParts;
    private String status;
    private LocalDateTime expireTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
