package com.high.category.controller;

import com.high.category.dto.CategoryNode;
import com.high.category.dto.CategorySaveRequest;
import com.high.category.entity.Category;
import com.high.category.service.CategoryService;
import com.high.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "分类管理")
@RestController
@RequestMapping("/admin/category")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    @Operation(summary = "查询分类树（Redis 缓存）")
    @GetMapping("/tree")
    public Result<List<CategoryNode>> tree() {
        return Result.success("success", categoryService.tree());
    }

    @Operation(summary = "查询全部分类（平铺）")
    @GetMapping("/list")
    public Result<List<Category>> list() {
        return Result.success("success", categoryService.listAll());
    }

    @Operation(summary = "新增分类")
    @PostMapping
    public Result<Category> create(@RequestBody CategorySaveRequest request) {
        return Result.success("success", categoryService.create(request));
    }

    @Operation(summary = "修改分类")
    @PutMapping("/{id}")
    public Result<Category> update(@PathVariable Long id, @RequestBody CategorySaveRequest request) {
        return Result.success("success", categoryService.update(id, request));
    }

    @Operation(summary = "删除分类")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        categoryService.delete(id);
        return Result.success("success", null);
    }
}
