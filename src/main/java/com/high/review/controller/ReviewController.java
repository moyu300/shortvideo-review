package com.high.review.controller;

import com.high.common.Result;
import com.high.review.dto.ManualReviewRequest;
import com.high.review.entity.ReviewRecord;
import com.high.review.entity.ReviewTask;
import com.high.review.service.ReviewQueryService;
import com.high.review.service.VideoLifecycleService;
import com.high.review.service.VideoPipelineService;
import com.high.video.entity.Video;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "审核管理")
@RestController
@RequestMapping("/admin/review")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewQueryService reviewQueryService;
    private final VideoPipelineService pipelineService;
    private final VideoLifecycleService lifecycleService;

    @Operation(summary = "查询视频的任务列表")
    @GetMapping("/tasks/{videoId}")
    public Result<List<ReviewTask>> tasks(@PathVariable Long videoId) {
        return Result.success("success", reviewQueryService.tasks(videoId));
    }

    @Operation(summary = "查询视频的审核记录")
    @GetMapping("/records/{videoId}")
    public Result<List<ReviewRecord>> records(@PathVariable Long videoId) {
        return Result.success("success", reviewQueryService.records(videoId));
    }

    @Operation(summary = "人工复审：通过或驳回")
    @PostMapping("/{videoId}/manual")
    public Result<Video> manual(@PathVariable Long videoId,
                                @RequestBody ManualReviewRequest request,
                                @RequestAttribute(value = "userId", required = false) Long reviewerId) {
        return Result.success("success", lifecycleService.manualReview(
                videoId, request.getResult(), request.getReason(), reviewerId, request.getRiskTagIds()));
    }

    @Operation(summary = "重新投递最新的未成功任务")
    @PostMapping("/requeue/{videoId}")
    public Result<Void> requeue(@PathVariable Long videoId) {
        pipelineService.requeue(videoId);
        return Result.success("已重新入队", null);
    }
}
