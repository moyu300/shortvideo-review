package com.high.video.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.high.common.Result;
import com.high.review.service.VideoLifecycleService;
import com.high.video.dto.PlaybackResponse;
import com.high.video.dto.VideoActionRequest;
import com.high.video.entity.Video;
import com.high.video.service.VideoPlaybackService;
import com.high.video.service.VideoQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "视频管理")
@RestController
@RequestMapping("/admin/video")
@RequiredArgsConstructor
public class VideoController {

    private final VideoQueryService videoQueryService;
    private final VideoLifecycleService lifecycleService;
    private final VideoPlaybackService playbackService;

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

    @Operation(summary = "获取视频播放地址")
    @GetMapping("/{id}/playback")
    public Result<PlaybackResponse> playback(@PathVariable Long id) {
        return Result.success("success", playbackService.playback(id));
    }

    @Operation(summary = "下架视频")
    @PostMapping("/{id}/takedown")
    public Result<Video> takedown(@PathVariable Long id,
                                  @RequestBody(required = false) VideoActionRequest request,
                                  @RequestAttribute(value = "userId", required = false) Long operatorId) {
        String reason = request == null ? null : request.getReason();
        return Result.success("success", lifecycleService.takedown(id, reason, operatorId));
    }

    @Operation(summary = "重新上架视频")
    @PostMapping("/{id}/republish")
    public Result<Video> republish(@PathVariable Long id,
                                   @RequestAttribute(value = "userId", required = false) Long operatorId) {
        return Result.success("success", lifecycleService.republish(id, operatorId));
    }
}
