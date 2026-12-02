package com.high.video.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.high.common.Result;
import com.high.video.entity.Video;
import com.high.video.service.VideoQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "视频管理")
@RestController
@RequestMapping("/admin/video")
@RequiredArgsConstructor
public class VideoController {

    private final VideoQueryService videoQueryService;

    @Operation(summary = "分页查询视频")
    @GetMapping("/page")
    public Result<Page<Video>> page(@RequestParam(defaultValue = "1") long pageNum,
                                    @RequestParam(defaultValue = "10") long pageSize,
                                    @RequestParam(required = false) String status) {
        return Result.success("success", videoQueryService.page(pageNum, pageSize, status));
    }

    @Operation(summary = "查询视频详情")
    @GetMapping("/{id}")
    public Result<Video> detail(@PathVariable Long id) {
        return Result.success("success", videoQueryService.detail(id));
    }
}
