package com.high.review.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class VideoTaskMessage {

    private Long taskId;
    private Long videoId;
    private String taskType;
}
