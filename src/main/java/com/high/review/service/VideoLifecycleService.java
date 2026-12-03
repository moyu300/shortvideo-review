package com.high.review.service;

import com.high.review.entity.ReviewRecord;
import com.high.review.entity.ReviewResult;
import com.high.review.entity.ReviewType;
import com.high.review.mapper.ReviewRecordMapper;
import com.high.stats.service.StatsService;
import com.high.tag.entity.Tag;
import com.high.tag.service.TagService;
import com.high.video.entity.Video;
import com.high.video.entity.VideoStatus;
import com.high.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 人工复审与视频生命周期操作：通过/驳回、下架、重新上架。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoLifecycleService {

    private final VideoMapper videoMapper;
    private final ReviewRecordMapper recordMapper;
    private final StatsService statsService;
    private final TagService tagService;

    @Transactional
    public Video manualReview(Long videoId, String result, String reason, Long reviewerId,
                              List<Long> riskTagIds) {
        Video video = requireVideo(videoId);
        if (!VideoStatus.PENDING_REVIEW.equals(video.getStatus())) {
            throw new IllegalArgumentException("视频当前状态不需要人工复审: " + video.getStatus());
        }

        String normalized = normalizeResult(result);
        boolean pass = ReviewResult.PASS.equals(normalized);
        List<Long> requestedRiskTags = riskTagIds == null ? List.of() : riskTagIds;
        if (!pass && requestedRiskTags.isEmpty()) {
            throw new IllegalArgumentException("驳回时必须选择至少一个风险标签");
        }
        List<Tag> riskTags = pass ? List.of() : tagService.validateRiskTags(requestedRiskTags);
        String riskTagNames = riskTags.stream().map(Tag::getName).collect(Collectors.joining("、"));

        video.setStatus(pass ? VideoStatus.PUBLISHED : VideoStatus.REJECTED);
        videoMapper.updateById(video);

        ReviewRecord record = new ReviewRecord();
        record.setVideoId(videoId);
        record.setReviewType(ReviewType.MANUAL);
        record.setResult(normalized);
        record.setRiskTags(StringUtils.hasText(riskTagNames) ? riskTagNames : null);
        record.setReason(StringUtils.hasText(reason)
                ? reason.trim()
                : (pass ? "人工复审通过" : "驳回：" + riskTagNames));
        record.setReviewerId(reviewerId);
        recordMapper.insert(record);

        if (!riskTags.isEmpty()) {
            tagService.bindRiskTags(videoId, riskTags);
        }

        if (pass) {
            statsService.incrementPass(video.getCategoryId());
        } else {
            statsService.incrementReject(video.getCategoryId());
        }
        log.info("人工复审完成: videoId={}, result={}, reviewerId={}", videoId, normalized, reviewerId);
        return video;
    }

    @Transactional
    public Video takedown(Long videoId, String reason, Long operatorId) {
        Video video = requireVideo(videoId);
        if (!VideoStatus.PUBLISHED.equals(video.getStatus())) {
            throw new IllegalArgumentException("只有已发布视频可以下架: " + video.getStatus());
        }

        video.setStatus(VideoStatus.TAKEN_DOWN);
        videoMapper.updateById(video);

        ReviewRecord record = new ReviewRecord();
        record.setVideoId(videoId);
        record.setReviewType(ReviewType.MANUAL);
        record.setResult(ReviewResult.REJECT);
        record.setReason(StringUtils.hasText(reason) ? "运营下架: " + reason.trim() : "运营下架");
        record.setReviewerId(operatorId);
        recordMapper.insert(record);

        log.info("视频下架: videoId={}, operatorId={}, reason={}", videoId, operatorId, reason);
        return video;
    }

    @Transactional
    public Video republish(Long videoId, Long operatorId) {
        Video video = requireVideo(videoId);
        if (!VideoStatus.TAKEN_DOWN.equals(video.getStatus())) {
            throw new IllegalArgumentException("只有已下架视频可以重新上架: " + video.getStatus());
        }

        video.setStatus(VideoStatus.PUBLISHED);
        videoMapper.updateById(video);

        ReviewRecord record = new ReviewRecord();
        record.setVideoId(videoId);
        record.setReviewType(ReviewType.MANUAL);
        record.setResult(ReviewResult.PASS);
        record.setReason("运营重新上架");
        record.setReviewerId(operatorId);
        recordMapper.insert(record);

        log.info("视频重新上架: videoId={}, operatorId={}", videoId, operatorId);
        return video;
    }

    private Video requireVideo(Long videoId) {
        Video video = videoMapper.selectById(videoId);
        if (video == null) {
            throw new IllegalArgumentException("视频不存在: " + videoId);
        }
        return video;
    }

    private String normalizeResult(String result) {
        String normalized = result == null ? "" : result.trim().toUpperCase();
        if (!ReviewResult.PASS.equals(normalized) && !ReviewResult.REJECT.equals(normalized)) {
            throw new IllegalArgumentException("审核结果必须是 PASS 或 REJECT");
        }
        return normalized;
    }
}
