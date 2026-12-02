package com.high.video.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.high.video.entity.Video;
import com.high.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class VideoQueryService {

    private final VideoMapper videoMapper;

    public Page<Video> page(long pageNum, long pageSize, String status) {
        long size = Math.min(Math.max(pageSize, 1), 100);
        Page<Video> page = new Page<>(Math.max(pageNum, 1), size);
        LambdaQueryWrapper<Video> wrapper = new LambdaQueryWrapper<Video>()
                .eq(StringUtils.hasText(status), Video::getStatus, status)
                .orderByDesc(Video::getId);
        return videoMapper.selectPage(page, wrapper);
    }

    public Video detail(Long id) {
        Video video = videoMapper.selectById(id);
        if (video == null) {
            throw new IllegalArgumentException("视频不存在: " + id);
        }
        return video;
    }
}
