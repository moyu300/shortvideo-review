package com.high.category.dto;

import lombok.Data;

@Data
public class CategorySaveRequest {

    private Long parentId;
    private String name;
    private Integer sort;
    private Integer status;
}
