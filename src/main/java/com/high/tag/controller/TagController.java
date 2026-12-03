package com.high.tag.controller;

import com.high.common.Result;
import com.high.tag.dto.TagBindRequest;
import com.high.tag.dto.TagSaveRequest;
import com.high.tag.entity.Tag;
import com.high.tag.service.TagService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@io.swagger.v3.oas.annotations.tags.Tag(name = "标签管理")
@RestController
@RequestMapping("/admin/tag")
@RequiredArgsConstructor
public class TagController {

    private final TagService tagService;

    @Operation(summary = "查询标签列表，type 可选 CONTENT/RISK")
    @GetMapping("/list")
    public Result<List<Tag>> list(@RequestParam(required = false) String type,
                                  @RequestParam(required = false) Integer status) {
        return Result.success("success", tagService.list(type, status));
    }

    @Operation(summary = "新增标签")
    @PostMapping
    public Result<Tag> create(@RequestBody TagSaveRequest request) {
        return Result.success("success", tagService.create(request));
    }

    @Operation(summary = "修改标签")
    @PutMapping("/{id}")
    public Result<Tag> update(@PathVariable Long id, @RequestBody TagSaveRequest request) {
        return Result.success("success", tagService.update(id, request));
    }

    @Operation(summary = "删除标签")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        tagService.delete(id);
        return Result.success("已删除", null);
    }

    @Operation(summary = "查询视频标签")
    @GetMapping("/video/{videoId}")
    public Result<List<Tag>> videoTags(@PathVariable Long videoId) {
        return Result.success("success", tagService.videoTags(videoId));
    }

    @Operation(summary = "覆盖视频的内容标签")
    @PutMapping("/video/{videoId}")
    public Result<List<Tag>> bindContentTags(@PathVariable Long videoId,
                                             @RequestBody TagBindRequest request) {
        tagService.bindContentTags(videoId, request.getTagIds());
        return Result.success("success", tagService.videoTags(videoId));
    }
}
