package com.high.review.dto;

import lombok.Data;

import java.util.List;

@Data
public class ManualReviewRequest {

    private String result;
    private String reason;
    private List<Long> riskTagIds;
}
