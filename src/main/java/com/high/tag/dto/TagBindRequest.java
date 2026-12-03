package com.high.tag.dto;

import lombok.Data;

import java.util.List;

@Data
public class TagBindRequest {

    private List<Long> tagIds;
}
