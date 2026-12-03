package com.high;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.high.config.RabbitMqConfig;
import com.high.review.dto.VideoTaskMessage;
import com.high.review.entity.ReviewFinding;
import com.high.review.entity.ReviewRecord;
import com.high.review.entity.ReviewResult;
import com.high.review.entity.ReviewTask;
import com.high.review.entity.ReviewType;
import com.high.review.entity.TaskStatus;
import com.high.review.entity.TaskType;
import com.high.review.machine.SimulatedMachineReviewer;
import com.high.review.mapper.ReviewFindingMapper;
import com.high.review.mapper.ReviewRecordMapper;
import com.high.review.mapper.ReviewTaskMapper;
import com.high.review.service.VideoPipelineService;
import com.high.stats.service.StatsService;
import com.high.tag.service.TagService;
import com.high.video.entity.Video;
import com.high.video.entity.VideoStatus;
import com.high.video.mapper.VideoMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VideoPipelineServiceTest {

    private ReviewTaskMapper taskMapper;
    private ReviewRecordMapper recordMapper;
    private ReviewFindingMapper findingMapper;
    private VideoMapper videoMapper;
    private RabbitTemplate rabbitTemplate;
    private StatsService statsService;
    private TagService tagService;
    private ObjectMapper objectMapper;
    private VideoPipelineService pipelineService;

    @BeforeEach
    void setUp() {
        taskMapper = mock(ReviewTaskMapper.class);
        recordMapper = mock(ReviewRecordMapper.class);
        findingMapper = mock(ReviewFindingMapper.class);
        videoMapper = mock(VideoMapper.class);
        rabbitTemplate = mock(RabbitTemplate.class);
        statsService = mock(StatsService.class);
        tagService = mock(TagService.class);
        objectMapper = new ObjectMapper();
        pipelineService = new VideoPipelineService(taskMapper, recordMapper, findingMapper, videoMapper,
                rabbitTemplate, objectMapper, statsService, new SimulatedMachineReviewer(), tagService);
        ReflectionTestUtils.setField(pipelineService, "maxAttempts", 3);
        ReflectionTestUtils.setField(pipelineService, "reviewMode", "auto");
    }

    @Test
    @DisplayName("转码成功：更新状态并投递审核消息")
    void transcodeSuccessPublishesReview() throws Exception {
        ReviewTask task = task(10L, 1L, TaskType.TRANSCODE, TaskStatus.PENDING, 0);
        Video video = video(1L, "ok video", VideoStatus.UPLOADED);
        when(taskMapper.selectById(10L)).thenReturn(task);
        when(videoMapper.selectById(1L)).thenReturn(video);
        when(taskMapper.selectLatestByVideoIdAndType(1L, TaskType.REVIEW)).thenReturn(null);
        doAnswer(invocation -> {
            ReviewTask created = invocation.getArgument(0);
            created.setId(20L);
            return 1;
        }).when(taskMapper).insert(any(ReviewTask.class));

        pipelineService.onTranscode(message(10L, 1L, TaskType.TRANSCODE));

        assertEquals(TaskStatus.SUCCESS, task.getStatus());
        assertEquals(1, task.getAttempts());
        assertEquals(VideoStatus.REVIEWING, video.getStatus());
        assertEquals(60, video.getDurationSec());
        verify(rabbitTemplate).convertAndSend(eq(RabbitMqConfig.VIDEO_EXCHANGE),
                eq(RabbitMqConfig.ROUTING_REVIEW), anyString());
        verify(taskMapper).insert(argThat((ReviewTask t) -> TaskType.REVIEW.equals(t.getTaskType())));
    }

    @Test
    @DisplayName("审核通过：写审核记录并发布")
    void reviewPassPublishesVideo() {
        ReviewTask task = task(20L, 1L, TaskType.REVIEW, TaskStatus.PENDING, 0);
        Video video = video(1L, "ok video", VideoStatus.REVIEWING);
        when(taskMapper.selectById(20L)).thenReturn(task);
        when(videoMapper.selectById(1L)).thenReturn(video);
        when(recordMapper.selectLatestByVideoIdAndType(1L, ReviewType.AUTO)).thenReturn(null);

        pipelineService.onReview(message(20L, 1L, TaskType.REVIEW));

        assertEquals(TaskStatus.SUCCESS, task.getStatus());
        assertEquals(VideoStatus.PUBLISHED, video.getStatus());

        ArgumentCaptor<ReviewRecord> captor = ArgumentCaptor.forClass(ReviewRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertEquals(ReviewResult.PASS, captor.getValue().getResult());
        verify(statsService).incrementPass(null);
    }

    @Test
    @DisplayName("人工复审模式：转码后进入待复审，不自动发布")
    void manualModeWaitsForReview() {
        ReflectionTestUtils.setField(pipelineService, "reviewMode", "manual");
        ReviewTask task = task(22L, 5L, TaskType.REVIEW, TaskStatus.PENDING, 0);
        Video video = video(5L, "ok video", VideoStatus.REVIEWING);
        when(taskMapper.selectById(22L)).thenReturn(task);
        when(videoMapper.selectById(5L)).thenReturn(video);

        pipelineService.onReview(message(22L, 5L, TaskType.REVIEW));

        assertEquals(VideoStatus.PENDING_REVIEW, video.getStatus());
        assertEquals(TaskStatus.SUCCESS, task.getStatus());

        ArgumentCaptor<ReviewRecord> captor = ArgumentCaptor.forClass(ReviewRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertEquals(ReviewType.AUTO, captor.getValue().getReviewType());
        assertEquals(ReviewResult.PASS, captor.getValue().getResult());
        verifyNoInteractions(statsService);
    }

    @Test
    @DisplayName("审核驳回：标题命中违规规则")
    void reviewRejectOnViolationTitle() {
        ReviewTask task = task(21L, 2L, TaskType.REVIEW, TaskStatus.PENDING, 0);
        Video video = video(2L, "违规视频", VideoStatus.REVIEWING);
        when(taskMapper.selectById(21L)).thenReturn(task);
        when(videoMapper.selectById(2L)).thenReturn(video);
        when(recordMapper.selectLatestByVideoIdAndType(2L, ReviewType.AUTO)).thenReturn(null);

        pipelineService.onReview(message(21L, 2L, TaskType.REVIEW));

        assertEquals(VideoStatus.REJECTED, video.getStatus());

        ArgumentCaptor<ReviewRecord> captor = ArgumentCaptor.forClass(ReviewRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertEquals(ReviewResult.REJECT, captor.getValue().getResult());
        assertTrue(captor.getValue().getRiskTags().contains("涉黄低俗"));
        verify(findingMapper, times(2)).insert(any(ReviewFinding.class));
        verify(statsService).incrementReject(null);
    }

    @Test
    @DisplayName("幂等：已完成任务跳过重复消息")
    void finishedTaskIsSkipped() {
        ReviewTask task = task(10L, 1L, TaskType.TRANSCODE, TaskStatus.SUCCESS, 1);
        when(taskMapper.selectById(10L)).thenReturn(task);

        pipelineService.onTranscode(message(10L, 1L, TaskType.TRANSCODE));

        verifyNoInteractions(videoMapper);
        verifyNoInteractions(rabbitTemplate);
        verify(taskMapper, never()).updateById(any(ReviewTask.class));
    }

    @Test
    @DisplayName("失败达到上限：任务置为 FAILED")
    void failureMarksFailedAfterMaxAttempts() {
        ReviewTask task = task(11L, 3L, TaskType.TRANSCODE, TaskStatus.RUNNING, 2);
        when(taskMapper.selectById(11L)).thenReturn(task);
        when(videoMapper.selectById(3L)).thenReturn(null);

        assertThrows(IllegalStateException.class,
                () -> pipelineService.onTranscode(message(11L, 3L, TaskType.TRANSCODE)));

        assertEquals(3, task.getAttempts());
        assertEquals(TaskStatus.FAILED, task.getStatus());
        verifyNoInteractions(rabbitTemplate);
    }

    private ReviewTask task(Long id, Long videoId, String type, String status, int attempts) {
        ReviewTask task = new ReviewTask();
        task.setId(id);
        task.setVideoId(videoId);
        task.setTaskType(type);
        task.setStatus(status);
        task.setAttempts(attempts);
        return task;
    }

    private Video video(Long id, String title, String status) {
        Video video = new Video();
        video.setId(id);
        video.setTitle(title);
        video.setStatus(status);
        return video;
    }

    private String message(Long taskId, Long videoId, String type) {
        try {
            return objectMapper.writeValueAsString(new VideoTaskMessage(taskId, videoId, type));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
