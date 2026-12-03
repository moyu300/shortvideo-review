package com.high;

import com.high.review.entity.ReviewRecord;
import com.high.review.entity.ReviewResult;
import com.high.review.entity.ReviewType;
import com.high.review.mapper.ReviewRecordMapper;
import com.high.review.service.VideoLifecycleService;
import com.high.stats.service.StatsService;
import com.high.tag.entity.Tag;
import com.high.tag.service.TagService;
import com.high.video.entity.Video;
import com.high.video.entity.VideoStatus;
import com.high.video.mapper.VideoMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VideoLifecycleServiceTest {

    private VideoMapper videoMapper;
    private ReviewRecordMapper recordMapper;
    private StatsService statsService;
    private TagService tagService;
    private VideoLifecycleService lifecycleService;

    @BeforeEach
    void setUp() {
        videoMapper = mock(VideoMapper.class);
        recordMapper = mock(ReviewRecordMapper.class);
        statsService = mock(StatsService.class);
        tagService = mock(TagService.class);
        lifecycleService = new VideoLifecycleService(videoMapper, recordMapper, statsService, tagService);
    }

    @Test
    @DisplayName("人工复审通过：发布并写入人工审核记录")
    void manualPassPublishesVideo() {
        Video video = video(1L, VideoStatus.PENDING_REVIEW);
        when(videoMapper.selectById(1L)).thenReturn(video);

        Video result = lifecycleService.manualReview(1L, "PASS", "内容正常", 7L, List.of());

        assertEquals(VideoStatus.PUBLISHED, result.getStatus());
        ArgumentCaptor<ReviewRecord> captor = ArgumentCaptor.forClass(ReviewRecord.class);
        verify(recordMapper).insert(captor.capture());
        ReviewRecord record = captor.getValue();
        assertEquals(ReviewType.MANUAL, record.getReviewType());
        assertEquals(ReviewResult.PASS, record.getResult());
        assertEquals("内容正常", record.getReason());
        assertEquals(7L, record.getReviewerId());
        verify(statsService).incrementPass(100L);
        verify(statsService, never()).incrementReject(anyLong());
    }

    @Test
    @DisplayName("人工复审驳回：视频进入 REJECTED 并累加驳回统计")
    void manualRejectRejectsVideo() {
        Video video = video(2L, VideoStatus.PENDING_REVIEW);
        when(videoMapper.selectById(2L)).thenReturn(video);
        Tag riskTag = tag(300L, "RISK", "涉黄低俗");
        when(tagService.validateRiskTags(List.of(300L))).thenReturn(List.of(riskTag));

        Video result = lifecycleService.manualReview(2L, "REJECT", "命中违规", 8L, List.of(300L));

        assertEquals(VideoStatus.REJECTED, result.getStatus());
        ArgumentCaptor<ReviewRecord> captor = ArgumentCaptor.forClass(ReviewRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertEquals("涉黄低俗", captor.getValue().getRiskTags());
        verify(tagService).bindRiskTags(2L, List.of(riskTag));
        verify(statsService).incrementReject(100L);
        verify(statsService, never()).incrementPass(anyLong());
    }

    @Test
    @DisplayName("人工复审驳回：必须选择风险标签")
    void manualRejectRequiresRiskTag() {
        Video video = video(7L, VideoStatus.PENDING_REVIEW);
        when(videoMapper.selectById(7L)).thenReturn(video);

        assertThrows(IllegalArgumentException.class,
                () -> lifecycleService.manualReview(7L, "REJECT", "违规", 8L, List.of()));
        verifyNoInteractions(recordMapper);
        verifyNoInteractions(statsService);
        verifyNoInteractions(tagService);
    }

    @Test
    @DisplayName("人工复审通过：风险标签快照为空")
    void manualPassHasNoRiskTags() {
        Video video = video(8L, VideoStatus.PENDING_REVIEW);
        when(videoMapper.selectById(8L)).thenReturn(video);

        lifecycleService.manualReview(8L, "PASS", null, 7L, null);

        ArgumentCaptor<ReviewRecord> captor = ArgumentCaptor.forClass(ReviewRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertNull(captor.getValue().getRiskTags());
        verifyNoInteractions(tagService);
    }

    @Test
    @DisplayName("人工复审：非待复审状态拒绝操作")
    void manualReviewRequiresPendingStatus() {
        when(videoMapper.selectById(3L)).thenReturn(video(3L, VideoStatus.PUBLISHED));

        assertThrows(IllegalArgumentException.class,
                () -> lifecycleService.manualReview(3L, "PASS", "ok", 7L, List.of()));
        verifyNoInteractions(recordMapper);
        verifyNoInteractions(statsService);
    }

    @Test
    @DisplayName("下架：已发布视频进入 TAKEN_DOWN 并写入人工操作记录")
    void takedownPublishedVideo() {
        Video video = video(4L, VideoStatus.PUBLISHED);
        when(videoMapper.selectById(4L)).thenReturn(video);

        Video result = lifecycleService.takedown(4L, "版权问题", 9L);

        assertEquals(VideoStatus.TAKEN_DOWN, result.getStatus());
        ArgumentCaptor<ReviewRecord> captor = ArgumentCaptor.forClass(ReviewRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertEquals(ReviewResult.REJECT, captor.getValue().getResult());
        assertTrue(captor.getValue().getReason().contains("运营下架"));
        verifyNoInteractions(statsService);
    }

    @Test
    @DisplayName("下架：非发布状态拒绝操作")
    void takedownRequiresPublishedStatus() {
        when(videoMapper.selectById(5L)).thenReturn(video(5L, VideoStatus.PENDING_REVIEW));

        assertThrows(IllegalArgumentException.class,
                () -> lifecycleService.takedown(5L, "test", 9L));
        verifyNoInteractions(recordMapper);
    }

    @Test
    @DisplayName("重新上架：已下架视频回到 PUBLISHED")
    void republishTakenDownVideo() {
        Video video = video(6L, VideoStatus.TAKEN_DOWN);
        when(videoMapper.selectById(6L)).thenReturn(video);

        Video result = lifecycleService.republish(6L, 9L);

        assertEquals(VideoStatus.PUBLISHED, result.getStatus());
        ArgumentCaptor<ReviewRecord> captor = ArgumentCaptor.forClass(ReviewRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertEquals(ReviewResult.PASS, captor.getValue().getResult());
        verifyNoInteractions(statsService);
    }

    private Tag tag(Long id, String type, String name) {
        Tag tag = new Tag();
        tag.setId(id);
        tag.setType(type);
        tag.setName(name);
        tag.setSeverity("HIGH");
        tag.setStatus(1);
        return tag;
    }

    private Video video(Long id, String status) {
        Video video = new Video();
        video.setId(id);
        video.setStatus(status);
        video.setCategoryId(100L);
        video.setTitle("test");
        return video;
    }
}
