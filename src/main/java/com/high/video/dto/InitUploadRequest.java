package com.high.video.dto;

import lombok.Data;

@Data
public class InitUploadRequest {

    private String fileName;
    private Long sizeBytes;
    private String contentType;
    private String title;
    private String description;
    private Long categoryId;
}
