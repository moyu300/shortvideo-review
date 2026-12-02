package com.high.review.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.high.common.Result;
import com.high.review.entity.ReviewRecord;
import com.high.review.entity.ReviewTask;
import com.high.review.mapper.ReviewRecordMapper;
import com.high.review.mapper.ReviewTaskMapper;
import com.high.review.service.VideoPipelineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "审核管理")
@RestController
@RequestMapping("/admin/review")
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewTaskMapper taskMapper;
    private final ReviewRecordMapper recordMapper;
    private final VideoPipelineService pipelineService;

    @Operation(summary = "查询视频的任务列表")
    @GetMapping("/tasks/{videoId}")
    public Result<List<ReviewTask>> tasks(@PathVariable Long videoId) {
        List<ReviewTask> tasks = taskMapper.selectList(new LambdaQueryWrapper<ReviewTask>()
                .eq(ReviewTask::getVideoId, videoId)
                .orderByAsc(ReviewTask::getId));
        return Result.success("success", tasks);
    }

    @Operation(summary = "查询视频的审核记录")
    @GetMapping("/records/{videoId}")
    public Result<List<ReviewRecord>> records(@PathVariable Long videoId) {
        List<ReviewRecord> records = recordMapper.selectList(new LambdaQueryWrapper<ReviewRecord>()
                .eq(ReviewRecord::getVideoId, videoId)
                .orderByAsc(ReviewRecord::getId));
        return Result.success("success", records);
    }

    @Operation(summary = "重新投递最新的未成功任务")
    @PostMapping("/requeue/{videoId}")
    public Result<Void> requeue(@PathVariable Long videoId) {
        pipelineService.requeue(videoId);
        return Result.success("已重新入队", null);
    }
}
