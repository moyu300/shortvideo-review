package com.high.video.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.high.video.dto.PartInfo;
import com.high.video.entity.Video;
import com.high.video.entity.VideoUploadSession;
import com.high.video.mapper.VideoMapper;
import com.high.video.mapper.VideoUploadSessionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 上传链路的数据库写入。MyBatis-Plus 使用独立的 DataSource 事务管理器。
 */
@Service
@RequiredArgsConstructor
public class VideoUploadTxService {

    private static final TypeReference<List<PartInfo>> PART_LIST = new TypeReference<>() {
    };

    private final VideoMapper videoMapper;
    private final VideoUploadSessionMapper sessionMapper;
    private final ObjectMapper objectMapper;

    @Transactional(transactionManager = "mybatisTransactionManager")
    public void saveSession(VideoUploadSession session) {
        sessionMapper.insert(session);
    }

    /**
     * 行锁内合并分片信息，避免并发分片上传丢失更新。
     */
    @Transactional(transactionManager = "mybatisTransactionManager")
    public List<PartInfo> recordPart(String uploadId, PartInfo part) {
        VideoUploadSession session = sessionMapper.selectByUploadIdForUpdate(uploadId);
        if (session == null) {
            throw new IllegalArgumentException("上传会话不存在: " + uploadId);
        }
        List<PartInfo> parts = parseParts(session.getUploadedParts());
        parts.removeIf(p -> p.getPartNumber() == part.getPartNumber());
        parts.add(part);
        parts.sort(Comparator.comparingInt(PartInfo::getPartNumber));
        session.setUploadedParts(writeParts(parts));
        sessionMapper.updateById(session);
        return parts;
    }

    @Transactional(transactionManager = "mybatisTransactionManager")
    public void complete(Video video, VideoUploadSession session) {
        videoMapper.updateById(video);
        sessionMapper.updateById(session);
    }

    @Transactional(transactionManager = "mybatisTransactionManager")
    public void abort(Video video, VideoUploadSession session) {
        videoMapper.updateById(video);
        sessionMapper.updateById(session);
    }

    public List<PartInfo> parseParts(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<>();
        }
        try {
            return new ArrayList<>(objectMapper.readValue(json, PART_LIST));
        } catch (Exception e) {
            throw new IllegalStateException("解析已上传分片失败", e);
        }
    }

    private String writeParts(List<PartInfo> parts) {
        try {
            return objectMapper.writeValueAsString(parts);
        } catch (Exception e) {
            throw new IllegalStateException("序列化已上传分片失败", e);
        }
    }
}
