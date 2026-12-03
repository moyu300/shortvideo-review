package com.high.video.service;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.AbortMultipartUploadRequest;
import com.amazonaws.services.s3.model.CompleteMultipartUploadRequest;
import com.amazonaws.services.s3.model.InitiateMultipartUploadRequest;
import com.amazonaws.services.s3.model.InitiateMultipartUploadResult;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PartETag;
import com.amazonaws.services.s3.model.UploadPartRequest;
import com.amazonaws.services.s3.model.UploadPartResult;
import com.high.config.MinioProperties;
import com.high.review.service.VideoPipelineService;
import com.high.stats.service.StatsService;
import com.high.tag.service.TagService;
import com.high.video.dto.InitUploadRequest;
import com.high.video.dto.InitUploadResponse;
import com.high.video.dto.PartInfo;
import com.high.video.dto.UploadSessionView;
import com.high.video.entity.UploadSessionStatus;
import com.high.video.entity.Video;
import com.high.video.entity.VideoStatus;
import com.high.video.entity.VideoUploadSession;
import com.high.video.mapper.VideoMapper;
import com.high.video.mapper.VideoUploadSessionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 视频分片上传：MinIO 兼容 S3 协议，使用 multipart upload 实现断点续传。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoUploadService {

    /** S3 要求除最后一片外，每个分片至少 5MB */
    private static final long MIN_PART_SIZE = 5L * 1024 * 1024;
    private static final int MAX_PARTS = 10000;

    private final AmazonS3 amazonS3;
    private final MinioProperties properties;
    private final VideoMapper videoMapper;
    private final VideoUploadSessionMapper sessionMapper;
    private final VideoUploadTxService txService;
    private final VideoPipelineService pipelineService;
    private final StatsService statsService;
    private final TagService tagService;

    public InitUploadResponse init(InitUploadRequest request, Long uploaderId) {
        validateInit(request);
        tagService.validateContentTags(request.getTagIds());
        String fileName = sanitizeFileName(request.getFileName());
        String contentType = StringUtils.hasText(request.getContentType())
                ? request.getContentType() : "application/octet-stream";

        Video video = new Video();
        video.setTitle(StringUtils.hasText(request.getTitle()) ? request.getTitle() : fileName);
        video.setDescription(request.getDescription());
        video.setCategoryId(request.getCategoryId());
        video.setBucket(properties.getBucket());
        video.setObjectKey(buildObjectKey(fileName));
        video.setFileName(fileName);
        video.setContentType(contentType);
        video.setSizeBytes(request.getSizeBytes());
        video.setDurationSec(request.getDurationSec() != null && request.getDurationSec() > 0
                ? request.getDurationSec() : null);
        video.setStatus(VideoStatus.UPLOADING);
        video.setUploaderId(uploaderId);
        videoMapper.insert(video);
        tagService.bindContentTags(video.getId(), request.getTagIds());

        String uploadId;
        try {
            ensureBucket();
            ObjectMetadata metadata = new ObjectMetadata();
            metadata.setContentType(contentType);
            InitiateMultipartUploadResult init = amazonS3.initiateMultipartUpload(
                    new InitiateMultipartUploadRequest(properties.getBucket(), video.getObjectKey(), metadata));
            uploadId = init.getUploadId();
        } catch (RuntimeException e) {
            markFailed(video);
            throw e;
        }

        int chunkSize = properties.getChunkSize();
        int totalParts = (int) ((request.getSizeBytes() + chunkSize - 1) / chunkSize);
        if (totalParts < 1 || totalParts > MAX_PARTS) {
            abortQuietly(video, uploadId);
            markFailed(video);
            throw new IllegalArgumentException("分片数不合法: " + totalParts + "，请调整分片大小");
        }

        VideoUploadSession session = new VideoUploadSession();
        session.setUploadId(uploadId);
        session.setVideoId(video.getId());
        session.setFileName(fileName);
        session.setSizeBytes(request.getSizeBytes());
        session.setChunkSize(chunkSize);
        session.setTotalParts(totalParts);
        session.setUploadedParts("[]");
        session.setStatus(UploadSessionStatus.UPLOADING);
        session.setExpireTime(LocalDateTime.now().plusHours(properties.getSessionExpireHours()));

        try {
            txService.saveSession(session);
        } catch (RuntimeException e) {
            abortQuietly(video, uploadId);
            markFailed(video);
            throw e;
        }

        return InitUploadResponse.builder()
                .videoId(video.getId())
                .uploadId(uploadId)
                .chunkSize(chunkSize)
                .totalParts(totalParts)
                .uploadedParts(List.of())
                .build();
    }

    public List<PartInfo> uploadPart(String uploadId, int partNumber, MultipartFile file) {
        VideoUploadSession session = getSession(uploadId);
        if (!UploadSessionStatus.UPLOADING.equals(session.getStatus())) {
            throw new IllegalArgumentException("上传会话状态不允许继续上传: " + session.getStatus());
        }
        if (partNumber < 1 || partNumber > session.getTotalParts()) {
            throw new IllegalArgumentException("分片编号超出范围: " + partNumber);
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("分片内容为空");
        }

        long size = file.getSize();
        if (size > session.getChunkSize()) {
            throw new IllegalArgumentException("分片大小超过限制: " + size + " > " + session.getChunkSize());
        }
        if (partNumber < session.getTotalParts() && size < MIN_PART_SIZE) {
            throw new IllegalArgumentException("非最后一个分片不能小于 5MB");
        }

        Video video = requireVideo(session.getVideoId());

        UploadPartResult result;
        try {
            UploadPartRequest request = new UploadPartRequest()
                    .withBucketName(video.getBucket())
                    .withKey(video.getObjectKey())
                    .withUploadId(uploadId)
                    .withPartNumber(partNumber)
                    .withPartSize(size)
                    .withInputStream(file.getInputStream());
            result = amazonS3.uploadPart(request);
        } catch (IOException e) {
            throw new IllegalStateException("读取分片失败", e);
        } catch (RuntimeException e) {
            throw new IllegalStateException("上传分片到 MinIO 失败: " + e.getMessage(), e);
        }

        return txService.recordPart(uploadId, new PartInfo(partNumber, result.getETag(), size));
    }

    public UploadSessionView getSessionView(String uploadId) {
        VideoUploadSession session = getSession(uploadId);
        return UploadSessionView.builder()
                .uploadId(session.getUploadId())
                .videoId(session.getVideoId())
                .fileName(session.getFileName())
                .sizeBytes(session.getSizeBytes())
                .chunkSize(session.getChunkSize())
                .totalParts(session.getTotalParts())
                .status(session.getStatus())
                .uploadedParts(txService.parseParts(session.getUploadedParts()))
                .build();
    }

    public Video complete(String uploadId) {
        VideoUploadSession session = getSession(uploadId);
        if (!UploadSessionStatus.UPLOADING.equals(session.getStatus())) {
            throw new IllegalArgumentException("上传会话状态不允许完成: " + session.getStatus());
        }

        List<PartInfo> parts = txService.parseParts(session.getUploadedParts());
        validatePartsComplete(session, parts);

        Video video = requireVideo(session.getVideoId());
        List<PartETag> partETags = parts.stream()
                .sorted(Comparator.comparingInt(PartInfo::getPartNumber))
                .map(p -> new PartETag(p.getPartNumber(), p.getEtag()))
                .toList();
        try {
            amazonS3.completeMultipartUpload(new CompleteMultipartUploadRequest(
                    video.getBucket(), video.getObjectKey(), uploadId, partETags));
        } catch (RuntimeException e) {
            throw new IllegalStateException("合并分片失败: " + e.getMessage(), e);
        }

        video.setStatus(VideoStatus.UPLOADED);
        session.setStatus(UploadSessionStatus.COMPLETED);
        txService.complete(video, session);

        // 上传完成后投递转码任务，进入异步审核流水线
        pipelineService.enqueueTranscode(video.getId());
        statsService.incrementUpload(video.getCategoryId());
        return video;
    }

    public void abort(String uploadId) {
        VideoUploadSession session = getSession(uploadId);
        if (UploadSessionStatus.ABORTED.equals(session.getStatus())) {
            return;
        }
        if (UploadSessionStatus.COMPLETED.equals(session.getStatus())) {
            throw new IllegalArgumentException("已完成的上传不能中止");
        }

        Video video = requireVideo(session.getVideoId());
        abortQuietly(video, uploadId);
        video.setStatus(VideoStatus.FAILED);
        session.setStatus(UploadSessionStatus.ABORTED);
        txService.abort(video, session);
    }

    private void validatePartsComplete(VideoUploadSession session, List<PartInfo> parts) {
        if (parts.size() != session.getTotalParts()) {
            throw new IllegalArgumentException("分片未上传完整: " + parts.size() + "/" + session.getTotalParts());
        }
        Set<Integer> partNumbers = parts.stream()
                .map(PartInfo::getPartNumber)
                .collect(Collectors.toSet());
        for (int i = 1; i <= session.getTotalParts(); i++) {
            if (!partNumbers.contains(i)) {
                throw new IllegalArgumentException("缺少分片: " + i);
            }
        }
        long uploaded = parts.stream().mapToLong(PartInfo::getSize).sum();
        if (uploaded != session.getSizeBytes()) {
            throw new IllegalArgumentException(
                    "已上传大小与文件大小不一致: " + uploaded + "/" + session.getSizeBytes());
        }
    }

    private VideoUploadSession getSession(String uploadId) {
        VideoUploadSession session = sessionMapper.selectByUploadId(uploadId);
        if (session == null) {
            throw new IllegalArgumentException("上传会话不存在: " + uploadId);
        }
        if (UploadSessionStatus.UPLOADING.equals(session.getStatus())
                && session.getExpireTime() != null
                && session.getExpireTime().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("上传会话已过期: " + uploadId);
        }
        return session;
    }

    private Video requireVideo(Long videoId) {
        Video video = videoMapper.selectById(videoId);
        if (video == null) {
            throw new IllegalArgumentException("视频不存在: " + videoId);
        }
        return video;
    }

    private void ensureBucket() {
        String bucket = properties.getBucket();
        try {
            if (!amazonS3.doesBucketExistV2(bucket)) {
                amazonS3.createBucket(bucket);
            }
        } catch (RuntimeException e) {
            throw new IllegalStateException("MinIO bucket 初始化失败: " + e.getMessage(), e);
        }
    }

    private void validateInit(InitUploadRequest request) {
        if (request == null || !StringUtils.hasText(request.getFileName())) {
            throw new IllegalArgumentException("文件名不能为空");
        }
        Long size = request.getSizeBytes();
        if (size == null || size <= 0) {
            throw new IllegalArgumentException("文件大小必须大于 0");
        }
        if (size > properties.getMaxFileSize()) {
            throw new IllegalArgumentException("文件超过大小上限: " + properties.getMaxFileSize());
        }
        if (properties.getChunkSize() <= 0) {
            throw new IllegalStateException("分片大小配置不合法");
        }
    }

    private String sanitizeFileName(String fileName) {
        String name = fileName.replace("\\", "/");
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.trim();
        if (!StringUtils.hasText(name)) {
            throw new IllegalArgumentException("文件名不能为空");
        }
        if (name.length() > 200) {
            throw new IllegalArgumentException("文件名过长");
        }
        return name;
    }

    private String buildObjectKey(String fileName) {
        String date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        return "videos/" + date + "/" + uuid + "/" + fileName;
    }

    private void markFailed(Video video) {
        video.setStatus(VideoStatus.FAILED);
        videoMapper.updateById(video);
    }

    private void abortQuietly(Video video, String uploadId) {
        try {
            amazonS3.abortMultipartUpload(new AbortMultipartUploadRequest(
                    video.getBucket(), video.getObjectKey(), uploadId));
        } catch (RuntimeException e) {
            log.warn("中止 MinIO multipart 失败: uploadId={}", uploadId, e);
        }
    }
}
