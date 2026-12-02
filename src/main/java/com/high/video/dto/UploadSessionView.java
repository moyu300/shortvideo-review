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
public class UploadSessionView {

    private String uploadId;
    private Long videoId;
    private String fileName;
    private long sizeBytes;
    private int chunkSize;
    private int totalParts;
    private String status;
    private List<PartInfo> uploadedParts;
}
