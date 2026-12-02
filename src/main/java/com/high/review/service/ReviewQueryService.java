package com.high.review.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.high.review.entity.ReviewRecord;
import com.high.review.entity.ReviewTask;
import com.high.review.mapper.ReviewRecordMapper;
import com.high.review.mapper.ReviewTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ReviewQueryService {

    private final ReviewTaskMapper taskMapper;
    private final ReviewRecordMapper recordMapper;

    public List<ReviewTask> tasks(Long videoId) {
        return taskMapper.selectList(new LambdaQueryWrapper<ReviewTask>()
                .eq(ReviewTask::getVideoId, videoId)
                .orderByAsc(ReviewTask::getId));
    }

    public List<ReviewRecord> records(Long videoId) {
        return recordMapper.selectList(new LambdaQueryWrapper<ReviewRecord>()
                .eq(ReviewRecord::getVideoId, videoId)
                .orderByAsc(ReviewRecord::getId));
    }
}
