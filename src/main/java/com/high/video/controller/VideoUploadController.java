package com.high.video.controller;

import com.high.common.Result;
import com.high.video.dto.InitUploadRequest;
import com.high.video.dto.InitUploadResponse;
import com.high.video.dto.PartInfo;
import com.high.video.dto.UploadSessionView;
import com.high.video.entity.Video;
import com.high.video.service.VideoUploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Tag(name = "视频上传")
@RestController
@RequestMapping("/admin/video/upload")
@RequiredArgsConstructor
public class VideoUploadController {

    private final VideoUploadService uploadService;

    @Operation(summary = "初始化分片上传")
    @PostMapping("/init")
    public Result<InitUploadResponse> init(@RequestBody InitUploadRequest request,
                                           @RequestAttribute(value = "userId", required = false) Long userId) {
        return Result.success("success", uploadService.init(request, userId));
    }

    @Operation(summary = "上传分片（partNumber 从 1 开始）")
    @PutMapping("/{uploadId}/part")
    public Result<List<PartInfo>> uploadPart(@PathVariable String uploadId,
                                             @RequestParam("partNumber") int partNumber,
                                             @RequestPart("file") MultipartFile file) {
        return Result.success("success", uploadService.uploadPart(uploadId, partNumber, file));
    }

    @Operation(summary = "查询上传进度（断点续传）")
    @GetMapping("/{uploadId}")
    public Result<UploadSessionView> session(@PathVariable String uploadId) {
        return Result.success("success", uploadService.getSessionView(uploadId));
    }

    @Operation(summary = "合并分片完成上传")
    @PostMapping("/{uploadId}/complete")
    public Result<Video> complete(@PathVariable String uploadId) {
        return Result.success("success", uploadService.complete(uploadId));
    }

    @Operation(summary = "中止上传")
    @DeleteMapping("/{uploadId}")
    public Result<Void> abort(@PathVariable String uploadId) {
        uploadService.abort(uploadId);
        return Result.success("已中止", null);
    }
}
