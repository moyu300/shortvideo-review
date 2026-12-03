package com.high.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "minio")
public class MinioProperties {

    private String endpoint = "http://localhost:9000";
    private String region = "us-east-1";
    private String accessKey = "minioadmin";
    private String secretKey = "minioadmin";
    private String bucket = "shortvideo";

    /** 分片大小，默认 16MB */
    private int chunkSize = 16 * 1024 * 1024;
    /** 单文件上限，默认 10GB */
    private long maxFileSize = 10L * 1024 * 1024 * 1024;
    /** 上传会话有效期（小时） */
    private int sessionExpireHours = 24;
    /** 播放预签名 URL 有效期（分钟） */
    private int playbackUrlMinutes = 30;
}
