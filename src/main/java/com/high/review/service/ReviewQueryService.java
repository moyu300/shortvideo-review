package com.high.review.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.high.review.entity.ReviewFinding;
import com.high.review.entity.ReviewRecord;
import com.high.review.entity.ReviewTask;
import com.high.review.mapper.ReviewFindingMapper;
import com.high.review.mapper.ReviewRecordMapper;
import com.high.review.mapper.ReviewTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ReviewQueryService {

    private final ReviewTaskMapper taskMapper;
    private final ReviewRecordMapper recordMapper;
    private final ReviewFindingMapper findingMapper;

    public List<ReviewTask> tasks(Long videoId) {
        return taskMapper.selectList(new LambdaQueryWrapper<ReviewTask>()
                .eq(ReviewTask::getVideoId, videoId)
                .orderByAsc(ReviewTask::getId));
    }

    public List<ReviewRecord> records(Long videoId) {
        List<ReviewRecord> records = recordMapper.selectList(new LambdaQueryWrapper<ReviewRecord>()
                .eq(ReviewRecord::getVideoId, videoId)
                .orderByAsc(ReviewRecord::getId));
        if (records.isEmpty()) {
            return records;
        }
        List<Long> recordIds = records.stream().map(ReviewRecord::getId).toList();
        List<ReviewFinding> findings = findingMapper.selectList(new LambdaQueryWrapper<ReviewFinding>()
                .in(ReviewFinding::getRecordId, recordIds)
                .orderByAsc(ReviewFinding::getStartSec));
        Map<Long, List<ReviewFinding>> grouped = new HashMap<>();
        for (ReviewFinding finding : findings) {
            grouped.computeIfAbsent(finding.getRecordId(), key -> new ArrayList<>()).add(finding);
        }
        records.forEach(record ->
                record.setFindings(grouped.getOrDefault(record.getId(), List.of())));
        return records;
    }
}
