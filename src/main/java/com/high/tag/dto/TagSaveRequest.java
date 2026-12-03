package com.high.tag.dto;

import lombok.Data;

@Data
public class TagSaveRequest {

    private String type;
    private String groupCode;
    private String name;
    private String severity;
    private Integer status;
    private Integer sort;
}
