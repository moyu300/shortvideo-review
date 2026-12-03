package com.high.review.service;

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
import com.high.review.machine.MachineFinding;
import com.high.review.machine.MachineReviewResult;
import com.high.review.machine.MachineReviewer;
import com.high.review.mapper.ReviewFindingMapper;
import com.high.review.mapper.ReviewRecordMapper;
import com.high.review.mapper.ReviewTaskMapper;
import com.high.stats.service.StatsService;
import com.high.tag.entity.Tag;
import com.high.tag.service.TagService;
import com.high.video.entity.Video;
import com.high.video.entity.VideoStatus;
import com.high.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 视频转码 / 审核流水线。
 * <p>
 * 转码和审核都通过 RabbitMQ 异步执行，任务状态记录在 review_task；
 * 失败由 Spring Retry 重试，超过次数后消息进入 video.dlq，任务标记 FAILED。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoPipelineService {

    private final ReviewTaskMapper taskMapper;
    private final ReviewRecordMapper recordMapper;
    private final ReviewFindingMapper findingMapper;
    private final VideoMapper videoMapper;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final StatsService statsService;
    private final MachineReviewer machineReviewer;
    private final TagService tagService;

    @Value("${video.pipeline.max-attempts:3}")
    private int maxAttempts;

    @Value("${video.review.mode:manual}")
    private String reviewMode;

    /**
     * 上传完成后调用：创建转码任务并投递消息。
     */
    public ReviewTask enqueueTranscode(Long videoId) {
        ReviewTask task = createTask(videoId, TaskType.TRANSCODE);
        try {
            publish(RabbitMqConfig.ROUTING_TRANSCODE, task);
        } catch (Exception e) {
            // 消息发送失败不影响上传结果，任务保持 PENDING，可通过 requeue 重新投递
            log.warn("发送转码消息失败: videoId={}, taskId={}", videoId, task.getId(), e);
        }
        return task;
    }

    @RabbitListener(queues = RabbitMqConfig.VIDEO_TRANSCODE_QUEUE)
    public void onTranscode(String payload) {
        VideoTaskMessage message = parse(payload);
        ReviewTask task = taskMapper.selectById(message.getTaskId());
        if (task == null) {
            log.warn("转码任务不存在，忽略消息: {}", payload);
            return;
        }
        if (isFinished(task)) {
            log.info("转码任务已结束，跳过重复消息: taskId={}, status={}", task.getId(), task.getStatus());
            return;
        }

        task.setAttempts(attempts(task) + 1);
        task.setStatus(TaskStatus.RUNNING);
        task.setErrorMsg(null);
        taskMapper.updateById(task);

        Video video = videoMapper.selectById(task.getVideoId());
        try {
            if (video == null) {
                throw new IllegalStateException("视频不存在: " + task.getVideoId());
            }
            video.setStatus(VideoStatus.TRANSCODING);
            videoMapper.updateById(video);

            simulateTranscode();

            if (video.getDurationSec() == null) {
                video.setDurationSec(60);
            }
            video.setStatus(VideoStatus.REVIEWING);
            videoMapper.updateById(video);

            ReviewTask reviewTask = getOrCreateReviewTask(video.getId());
            // 先投递审核消息，成功后再把转码任务置为 SUCCESS，避免消息丢失后无法重试
            publish(RabbitMqConfig.ROUTING_REVIEW, reviewTask);

            task.setStatus(TaskStatus.SUCCESS);
            taskMapper.updateById(task);
            log.info("转码完成: videoId={}, taskId={}", video.getId(), task.getId());
        } catch (Exception e) {
            onFailure(task, video, e);
            throw new IllegalStateException("转码任务失败: taskId=" + task.getId(), e);
        }
    }

    @RabbitListener(queues = RabbitMqConfig.VIDEO_REVIEW_QUEUE)
    public void onReview(String payload) {
        VideoTaskMessage message = parse(payload);
        ReviewTask task = taskMapper.selectById(message.getTaskId());
        if (task == null) {
            log.warn("审核任务不存在，忽略消息: {}", payload);
            return;
        }
        if (isFinished(task)) {
            log.info("审核任务已结束，跳过重复消息: taskId={}, status={}", task.getId(), task.getStatus());
            return;
        }

        task.setAttempts(attempts(task) + 1);
        task.setStatus(TaskStatus.RUNNING);
        task.setErrorMsg(null);
        taskMapper.updateById(task);

        Video video = videoMapper.selectById(task.getVideoId());
        try {
            if (video == null) {
                throw new IllegalStateException("视频不存在: " + task.getVideoId());
            }
            video.setStatus(VideoStatus.REVIEWING);
            videoMapper.updateById(video);

            MachineReviewResult machine = machineReviewer.review(video);
            boolean reject = ReviewResult.REJECT.equals(machine.result());
            boolean manual = !"auto".equalsIgnoreCase(reviewMode);

            // 幂等：同一视频已有自动审核记录时不重复写入
            boolean newRecord = false;
            ReviewRecord existing = recordMapper.selectLatestByVideoIdAndType(video.getId(), ReviewType.AUTO);
            if (existing == null) {
                saveMachineRecord(video, machine);
                newRecord = true;
            }

            if (manual) {
                video.setStatus(VideoStatus.PENDING_REVIEW);
                videoMapper.updateById(video);
                task.setStatus(TaskStatus.SUCCESS);
                taskMapper.updateById(task);
                log.info("机器审核完成，等待人工复审: videoId={}, machineResult={}, taskId={}",
                        video.getId(), machine.result(), task.getId());
                return;
            }

            video.setStatus(reject ? VideoStatus.REJECTED : VideoStatus.PUBLISHED);
            videoMapper.updateById(video);

            task.setStatus(TaskStatus.SUCCESS);
            taskMapper.updateById(task);

            // 只在首次生成审核记录时累加统计，避免重复消息重复计数
            if (newRecord) {
                if (reject) {
                    statsService.incrementReject(video.getCategoryId());
                } else {
                    statsService.incrementPass(video.getCategoryId());
                }
            }
            log.info("审核完成: videoId={}, result={}, taskId={}", video.getId(), machine.result(), task.getId());
        } catch (Exception e) {
            onFailure(task, video, e);
            throw new IllegalStateException("审核任务失败: taskId=" + task.getId(), e);
        }
    }

    /**
     * 手动重新投递最新一个未成功的任务，用于消息发送失败或死信后的恢复。
     */
    public void requeue(Long videoId) {
        ReviewTask task = taskMapper.selectLatestByVideoId(videoId);
        if (task == null) {
            throw new IllegalArgumentException("没有可重入队的任务: " + videoId);
        }
        if (TaskStatus.SUCCESS.equals(task.getStatus())) {
            throw new IllegalArgumentException("任务已成功，无需重入队: " + videoId);
        }
        task.setStatus(TaskStatus.PENDING);
        task.setAttempts(0);
        task.setErrorMsg(null);
        taskMapper.updateById(task);

        String routingKey = TaskType.REVIEW.equals(task.getTaskType())
                ? RabbitMqConfig.ROUTING_REVIEW : RabbitMqConfig.ROUTING_TRANSCODE;
        publish(routingKey, task);
    }

    private ReviewTask createTask(Long videoId, String taskType) {
        ReviewTask task = new ReviewTask();
        task.setVideoId(videoId);
        task.setTaskType(taskType);
        task.setStatus(TaskStatus.PENDING);
        task.setAttempts(0);
        taskMapper.insert(task);
        return task;
    }

    private ReviewTask getOrCreateReviewTask(Long videoId) {
        ReviewTask existing = taskMapper.selectLatestByVideoIdAndType(videoId, TaskType.REVIEW);
        if (existing != null && !TaskStatus.FAILED.equals(existing.getStatus())) {
            return existing;
        }
        return createTask(videoId, TaskType.REVIEW);
    }

    private void onFailure(ReviewTask task, Video video, Exception e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (msg.length() > 900) {
            msg = msg.substring(0, 900);
        }
        task.setErrorMsg(msg);

        if (attempts(task) >= maxAttempts) {
            task.setStatus(TaskStatus.FAILED);
            if (video != null) {
                video.setStatus(VideoStatus.FAILED);
                videoMapper.updateById(video);
            }
        } else {
            task.setStatus(TaskStatus.RUNNING);
        }
        taskMapper.updateById(task);
        log.warn("任务失败: taskId={}, attempts={}, msg={}", task.getId(), task.getAttempts(), msg);
    }

    private void publish(String routingKey, ReviewTask task) {
        VideoTaskMessage message = new VideoTaskMessage(task.getId(), task.getVideoId(), task.getTaskType());
        try {
            String payload = objectMapper.writeValueAsString(message);
            rabbitTemplate.convertAndSend(RabbitMqConfig.VIDEO_EXCHANGE, routingKey, payload);
            log.info("发送任务消息: routingKey={}, taskId={}, videoId={}",
                    routingKey, task.getId(), task.getVideoId());
        } catch (Exception e) {
            throw new IllegalStateException("发送任务消息失败: " + routingKey, e);
        }
    }

    private VideoTaskMessage parse(String payload) {
        try {
            return objectMapper.readValue(payload, VideoTaskMessage.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("任务消息格式错误", e);
        }
    }

    private boolean isFinished(ReviewTask task) {
        return TaskStatus.SUCCESS.equals(task.getStatus()) || TaskStatus.FAILED.equals(task.getStatus());
    }

    private int attempts(ReviewTask task) {
        return task.getAttempts() == null ? 0 : task.getAttempts();
    }

    private void saveMachineRecord(Video video, MachineReviewResult machine) {
        List<MachineFinding> findings = machine.findings() == null ? List.of() : machine.findings();
        List<String> labels = findings.stream()
                .map(MachineFinding::label)
                .distinct()
                .toList();

        ReviewRecord record = new ReviewRecord();
        record.setVideoId(video.getId());
        record.setReviewType(ReviewType.AUTO);
        record.setResult(machine.result());
        record.setReason(machine.reason());
        record.setRiskTags(labels.isEmpty() ? null : String.join("、", labels));
        recordMapper.insert(record);

        List<Tag> riskTags = tagService.findRiskTagsByNames(labels);
        Map<String, Long> tagIds = riskTags.stream()
                .collect(Collectors.toMap(Tag::getName, Tag::getId, (first, second) -> first));
        for (MachineFinding finding : findings) {
            ReviewFinding entity = new ReviewFinding();
            entity.setVideoId(video.getId());
            entity.setRecordId(record.getId());
            entity.setTagId(tagIds.get(finding.label()));
            entity.setLabel(finding.label());
            entity.setStartSec(finding.startSec());
            entity.setEndSec(finding.endSec());
            entity.setConfidence(finding.confidence());
            entity.setProvider("SIMULATED");
            findingMapper.insert(entity);
        }
        if (!riskTags.isEmpty()) {
            tagService.bindRiskTags(video.getId(), riskTags);
        }
    }

    private void simulateTranscode() throws InterruptedException {
        Thread.sleep(200);
    }
}
