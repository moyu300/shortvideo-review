package com.high.video.service;

import com.amazonaws.HttpMethod;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.GeneratePresignedUrlRequest;
import com.high.config.MinioProperties;
import com.high.video.dto.PlaybackResponse;
import com.high.video.entity.Video;
import com.high.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.URL;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

@Service
@RequiredArgsConstructor
public class VideoPlaybackService {

    private final AmazonS3 amazonS3;
    private final MinioProperties properties;
    private final VideoMapper videoMapper;

    public PlaybackResponse playback(Long videoId) {
        Video video = videoMapper.selectById(videoId);
        if (video == null) {
            throw new IllegalArgumentException("视频不存在: " + videoId);
        }
        if (!StringUtils.hasText(video.getObjectKey())) {
            throw new IllegalArgumentException("视频文件尚未上传");
        }
        Duration ttl = Duration.ofMinutes(Math.max(1, properties.getPlaybackUrlMinutes()));
        Date expiration = Date.from(Instant.now().plus(ttl));
        URL url = amazonS3.generatePresignedUrl(new GeneratePresignedUrlRequest(
                properties.getBucket(), video.getObjectKey())
                .withMethod(HttpMethod.GET)
                .withExpiration(expiration));
        return new PlaybackResponse(url.toString(), expiration.getTime());
    }
}
