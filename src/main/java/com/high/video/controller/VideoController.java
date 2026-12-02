package com.high.video.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.high.common.Result;
import com.high.video.entity.Video;
import com.high.video.mapper.VideoMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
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

    private final VideoMapper videoMapper;

    @Operation(summary = "分页查询视频")
    @GetMapping("/page")
    public Result<Page<Video>> page(@RequestParam(defaultValue = "1") long pageNum,
                                    @RequestParam(defaultValue = "10") long pageSize,
                                    @RequestParam(required = false) String status) {
        long size = Math.min(Math.max(pageSize, 1), 100);
        Page<Video> page = new Page<>(Math.max(pageNum, 1), size);
        LambdaQueryWrapper<Video> wrapper = new LambdaQueryWrapper<Video>()
                .eq(StringUtils.hasText(status), Video::getStatus, status)
                .orderByDesc(Video::getId);
        return Result.success("success", videoMapper.selectPage(page, wrapper));
    }

    @Operation(summary = "查询视频详情")
    @GetMapping("/{id}")
    public Result<Video> detail(@PathVariable Long id) {
        Video video = videoMapper.selectById(id);
        if (video == null) {
            throw new IllegalArgumentException("视频不存在: " + id);
        }
        return Result.success("success", video);
    }
}
