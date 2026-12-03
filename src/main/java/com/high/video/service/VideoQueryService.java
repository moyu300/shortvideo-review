package com.high.video.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.high.tag.entity.Tag;
import com.high.tag.service.TagService;
import com.high.video.entity.Video;
import com.high.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VideoQueryService {

    private final VideoMapper videoMapper;
    private final TagService tagService;

    public Page<Video> page(long pageNum, long pageSize, String status) {
        long size = Math.min(Math.max(pageSize, 1), 100);
        Page<Video> page = new Page<>(Math.max(pageNum, 1), size);
        LambdaQueryWrapper<Video> wrapper = new LambdaQueryWrapper<Video>()
                .eq(StringUtils.hasText(status), Video::getStatus, status)
                .orderByDesc(Video::getId);
        Page<Video> result = videoMapper.selectPage(page, wrapper);

        List<Long> videoIds = result.getRecords().stream().map(Video::getId).toList();
        Map<Long, List<Tag>> tagMap = tagService.tagsByVideoIds(videoIds);
        result.getRecords().forEach(video ->
                video.setTags(tagMap.getOrDefault(video.getId(), List.of())));
        return result;
    }

    public Video detail(Long id) {
        Video video = videoMapper.selectById(id);
        if (video == null) {
            throw new IllegalArgumentException("视频不存在: " + id);
        }
        video.setTags(tagService.videoTags(id));
        return video;
    }
}
