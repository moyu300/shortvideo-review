package com.high;

import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.model.AbortMultipartUploadRequest;
import com.amazonaws.services.s3.model.CompleteMultipartUploadResult;
import com.amazonaws.services.s3.model.InitiateMultipartUploadRequest;
import com.amazonaws.services.s3.model.InitiateMultipartUploadResult;
import com.amazonaws.services.s3.model.UploadPartRequest;
import com.amazonaws.services.s3.model.UploadPartResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.high.config.MinioProperties;
import com.high.review.service.VideoPipelineService;
import com.high.stats.service.StatsService;
import com.high.tag.service.TagService;
import com.high.video.dto.InitUploadRequest;
import com.high.video.dto.InitUploadResponse;
import com.high.video.dto.PartInfo;
import com.high.video.entity.UploadSessionStatus;
import com.high.video.entity.Video;
import com.high.video.entity.VideoStatus;
import com.high.video.entity.VideoUploadSession;
import com.high.video.mapper.VideoMapper;
import com.high.video.mapper.VideoUploadSessionMapper;
import com.high.video.service.VideoUploadService;
import com.high.video.service.VideoUploadTxService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class VideoUploadServiceTest {

    private AmazonS3 amazonS3;
    private VideoMapper videoMapper;
    private VideoUploadSessionMapper sessionMapper;
    private VideoUploadTxService txService;
    private VideoPipelineService pipelineService;
    private StatsService statsService;
    private TagService tagService;
    private VideoUploadService uploadService;

    @BeforeEach
    void setUp() {
        amazonS3 = mock(AmazonS3.class);
        videoMapper = mock(VideoMapper.class);
        sessionMapper = mock(VideoUploadSessionMapper.class);
        txService = spy(new VideoUploadTxService(videoMapper, sessionMapper, new ObjectMapper()));
        pipelineService = mock(VideoPipelineService.class);
        statsService = mock(StatsService.class);
        tagService = mock(TagService.class);

        MinioProperties properties = new MinioProperties();
        properties.setBucket("shortvideo");
        properties.setChunkSize(8 * 1024 * 1024);
        properties.setMaxFileSize(10L * 1024 * 1024 * 1024);
        properties.setSessionExpireHours(24);

        uploadService = new VideoUploadService(amazonS3, properties, videoMapper, sessionMapper,
                txService, pipelineService, statsService, tagService);
    }

    @Test
    @DisplayName("初始化上传：创建 multipart 和上传会话")
    void initCreatesMultipartUploadAndSession() {
        InitUploadRequest request = new InitUploadRequest();
        request.setFileName("clip.mp4");
        request.setSizeBytes(10L * 1024 * 1024);
        request.setContentType("video/mp4");

        when(amazonS3.doesBucketExistV2("shortvideo")).thenReturn(true);
        InitiateMultipartUploadResult initResult = mock(InitiateMultipartUploadResult.class);
        when(initResult.getUploadId()).thenReturn("upload-1");
        when(amazonS3.initiateMultipartUpload(any(InitiateMultipartUploadRequest.class))).thenReturn(initResult);
        doAnswer(invocation -> {
            Video video = invocation.getArgument(0);
            video.setId(100L);
            return 1;
        }).when(videoMapper).insert(any(Video.class));
        doNothing().when(txService).saveSession(any(VideoUploadSession.class));

        InitUploadResponse response = uploadService.init(request, 7L);

        assertEquals(100L, response.getVideoId());
        assertEquals("upload-1", response.getUploadId());
        assertEquals(8 * 1024 * 1024, response.getChunkSize());
        assertEquals(2, response.getTotalParts());

        ArgumentCaptor<VideoUploadSession> captor = ArgumentCaptor.forClass(VideoUploadSession.class);
        verify(txService).saveSession(captor.capture());
        VideoUploadSession session = captor.getValue();
        assertEquals(100L, session.getVideoId());
        assertEquals(2, session.getTotalParts());
        assertEquals(UploadSessionStatus.UPLOADING, session.getStatus());
        assertEquals("[]", session.getUploadedParts());
    }

    @Test
    @DisplayName("初始化上传：10GB 文件生成 1280 个分片")
    void initAcceptsTenGigabyteFile() {
        InitUploadRequest request = new InitUploadRequest();
        request.setFileName("huge.mp4");
        request.setSizeBytes(10L * 1024 * 1024 * 1024);
        request.setContentType("video/mp4");

        when(amazonS3.doesBucketExistV2("shortvideo")).thenReturn(true);
        InitiateMultipartUploadResult initResult = mock(InitiateMultipartUploadResult.class);
        when(initResult.getUploadId()).thenReturn("upload-huge");
        when(amazonS3.initiateMultipartUpload(any(InitiateMultipartUploadRequest.class))).thenReturn(initResult);
        doAnswer(invocation -> {
            Video video = invocation.getArgument(0);
            video.setId(200L);
            return 1;
        }).when(videoMapper).insert(any(Video.class));
        doNothing().when(txService).saveSession(any(VideoUploadSession.class));

        InitUploadResponse response = uploadService.init(request, 7L);

        assertEquals(1280, response.getTotalParts());
        assertEquals(8 * 1024 * 1024, response.getChunkSize());
    }

    @Test
    @DisplayName("初始化上传：拒绝超过大小上限的文件")
    void initRejectsOversizedFile() {
        InitUploadRequest request = new InitUploadRequest();
        request.setFileName("big.mp4");
        request.setSizeBytes(10L * 1024 * 1024 * 1024 + 1);

        assertThrows(IllegalArgumentException.class, () -> uploadService.init(request, 1L));
        verifyNoInteractions(amazonS3);
        verifyNoInteractions(videoMapper);
    }

    @Test
    @DisplayName("上传分片：记录 ETag")
    void uploadPartRecordsEtag() throws Exception {
        VideoUploadSession session = new VideoUploadSession();
        session.setUploadId("u1");
        session.setVideoId(100L);
        session.setChunkSize(8 * 1024 * 1024);
        session.setTotalParts(2);
        session.setSizeBytes(10L * 1024 * 1024);
        session.setStatus(UploadSessionStatus.UPLOADING);
        session.setExpireTime(LocalDateTime.now().plusHours(1));
        session.setUploadedParts("[]");
        when(sessionMapper.selectByUploadId("u1")).thenReturn(session);

        Video video = new Video();
        video.setId(100L);
        video.setBucket("shortvideo");
        video.setObjectKey("videos/x/clip.mp4");
        when(videoMapper.selectById(100L)).thenReturn(video);

        UploadPartResult partResult = mock(UploadPartResult.class);
        when(partResult.getETag()).thenReturn("\"etag-1\"");
        when(amazonS3.uploadPart(any(UploadPartRequest.class))).thenReturn(partResult);

        PartInfo expected = new PartInfo(1, "\"etag-1\"", 8L * 1024 * 1024);
        doReturn(List.of(expected)).when(txService).recordPart(eq("u1"), any(PartInfo.class));

        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(8L * 1024 * 1024);
        when(file.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[0]));

        List<PartInfo> parts = uploadService.uploadPart("u1", 1, file);

        assertEquals(1, parts.size());
        assertEquals("\"etag-1\"", parts.get(0).getEtag());
        verify(amazonS3).uploadPart(any(UploadPartRequest.class));
    }

    @Test
    @DisplayName("完成上传：分片不完整时拒绝合并")
    void completeRejectsIncompleteParts() {
        VideoUploadSession session = new VideoUploadSession();
        session.setUploadId("u1");
        session.setVideoId(100L);
        session.setTotalParts(2);
        session.setSizeBytes(10L * 1024 * 1024);
        session.setStatus(UploadSessionStatus.UPLOADING);
        session.setUploadedParts("[{\"partNumber\":1,\"etag\":\"e\",\"size\":8388608}]");
        when(sessionMapper.selectByUploadId("u1")).thenReturn(session);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> uploadService.complete("u1"));

        assertTrue(ex.getMessage().contains("分片未上传完整"));
        verifyNoInteractions(amazonS3);
    }

    @Test
    @DisplayName("完成上传：合并 multipart 并更新状态")
    void completeMergesMultipart() {
        VideoUploadSession session = new VideoUploadSession();
        session.setUploadId("u1");
        session.setVideoId(100L);
        session.setTotalParts(1);
        session.setSizeBytes(10L * 1024 * 1024);
        session.setStatus(UploadSessionStatus.UPLOADING);
        session.setUploadedParts("[{\"partNumber\":1,\"etag\":\"\\\"etag-1\\\"\",\"size\":10485760}]");
        when(sessionMapper.selectByUploadId("u1")).thenReturn(session);

        Video video = new Video();
        video.setId(100L);
        video.setBucket("shortvideo");
        video.setObjectKey("videos/x/clip.mp4");
        video.setStatus(VideoStatus.UPLOADING);
        when(videoMapper.selectById(100L)).thenReturn(video);

        when(amazonS3.completeMultipartUpload(any())).thenReturn(mock(CompleteMultipartUploadResult.class));
        doNothing().when(txService).complete(any(Video.class), any(VideoUploadSession.class));

        Video result = uploadService.complete("u1");

        assertEquals(VideoStatus.UPLOADED, result.getStatus());
        assertEquals(UploadSessionStatus.COMPLETED, session.getStatus());
        verify(txService).complete(video, session);
        verify(pipelineService).enqueueTranscode(100L);
        verify(statsService).incrementUpload(null);
    }

    @Test
    @DisplayName("中止上传：调用 abort 并更新状态")
    void abortUpdatesStatusAndAbortsMultipart() {
        VideoUploadSession session = new VideoUploadSession();
        session.setUploadId("u1");
        session.setVideoId(100L);
        session.setStatus(UploadSessionStatus.UPLOADING);
        when(sessionMapper.selectByUploadId("u1")).thenReturn(session);

        Video video = new Video();
        video.setId(100L);
        video.setBucket("shortvideo");
        video.setObjectKey("videos/x/clip.mp4");
        when(videoMapper.selectById(100L)).thenReturn(video);
        doNothing().when(txService).abort(any(Video.class), any(VideoUploadSession.class));

        uploadService.abort("u1");

        assertEquals(VideoStatus.FAILED, video.getStatus());
        assertEquals(UploadSessionStatus.ABORTED, session.getStatus());
        verify(amazonS3).abortMultipartUpload(any(AbortMultipartUploadRequest.class));
        verify(txService).abort(video, session);
    }
}
