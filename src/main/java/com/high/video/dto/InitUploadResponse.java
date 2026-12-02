package com.high.video.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InitUploadResponse {

    private Long videoId;
    private String uploadId;
    private int chunkSize;
    private int totalParts;
    private List<PartInfo> uploadedParts;
}
