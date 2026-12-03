package com.high.tag.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.high.tag.dto.TagSaveRequest;
import com.high.tag.entity.Tag;
import com.high.tag.entity.VideoTag;
import com.high.tag.mapper.TagMapper;
import com.high.tag.mapper.VideoTagMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 标签管理：内容标签用于运营检索，风险标签用于审核驳回原因。
 */
@Service
@RequiredArgsConstructor
public class TagService {

    private static final Set<String> TYPES = Set.of(Tag.TYPE_CONTENT, Tag.TYPE_RISK);
    private static final Set<String> SEVERITIES = Set.of("BLOCK", "HIGH", "MEDIUM", "LOW");
    private static final Comparator<Tag> TAG_ORDER = Comparator
            .comparing(Tag::getType, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Tag::getSort, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Tag::getId, Comparator.nullsLast(Comparator.naturalOrder()));

    private final TagMapper tagMapper;
    private final VideoTagMapper videoTagMapper;

    public List<Tag> list(String type, Integer status) {
        String normalizedType = StringUtils.hasText(type) ? normalizeType(type) : null;
        LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<Tag>()
                .eq(normalizedType != null, Tag::getType, normalizedType)
                .eq(status != null, Tag::getStatus, status)
                .orderByAsc(Tag::getType)
                .orderByAsc(Tag::getGroupCode)
                .orderByAsc(Tag::getSort)
                .orderByAsc(Tag::getId);
        return tagMapper.selectList(wrapper);
    }

    @Transactional
    public Tag create(TagSaveRequest request) {
        String type = requireType(request.getType());
        String name = requireName(request.getName());
        String groupCode = requireGroupCode(request.getGroupCode());
        String severity = normalizeSeverity(type, request.getSeverity());
        ensureUnique(type, name, null);

        Tag tag = new Tag();
        tag.setType(type);
        tag.setGroupCode(groupCode);
        tag.setName(name);
        tag.setSeverity(severity);
        tag.setStatus(normalizeStatus(request.getStatus()));
        tag.setSort(request.getSort() == null ? 0 : request.getSort());
        tagMapper.insert(tag);
        return tag;
    }

    @Transactional
    public Tag update(Long id, TagSaveRequest request) {
        Tag tag = requireTag(id);
        String name = requireName(request.getName());
        String groupCode = requireGroupCode(request.getGroupCode());
        String severity = normalizeSeverity(tag.getType(), request.getSeverity());
        ensureUnique(tag.getType(), name, id);

        tag.setGroupCode(groupCode);
        tag.setName(name);
        tag.setSeverity(severity);
        if (request.getStatus() != null) {
            tag.setStatus(normalizeStatus(request.getStatus()));
        }
        if (request.getSort() != null) {
            tag.setSort(request.getSort());
        }
        tagMapper.updateById(tag);
        return tag;
    }

    @Transactional
    public void delete(Long id) {
        requireTag(id);
        videoTagMapper.delete(new LambdaQueryWrapper<VideoTag>().eq(VideoTag::getTagId, id));
        tagMapper.deleteById(id);
    }

    public List<Tag> videoTags(Long videoId) {
        List<VideoTag> links = videoTagMapper.selectList(new LambdaQueryWrapper<VideoTag>()
                .eq(VideoTag::getVideoId, videoId));
        if (links.isEmpty()) {
            return List.of();
        }
        Set<Long> tagIds = links.stream().map(VideoTag::getTagId).collect(Collectors.toCollection(LinkedHashSet::new));
        List<Tag> tags = tagMapper.selectBatchIds(tagIds);
        return tags.stream().sorted(TAG_ORDER).toList();
    }

    /**
     * 批量查询视频标签，用于列表页一次性回填，避免 N+1。
     */
    public Map<Long, List<Tag>> tagsByVideoIds(Collection<Long> videoIds) {
        if (videoIds == null || videoIds.isEmpty()) {
            return Map.of();
        }
        List<VideoTag> links = videoTagMapper.selectList(new LambdaQueryWrapper<VideoTag>()
                .in(VideoTag::getVideoId, videoIds));
        if (links.isEmpty()) {
            return Map.of();
        }
        Set<Long> tagIds = links.stream().map(VideoTag::getTagId).collect(Collectors.toSet());
        Map<Long, Tag> tagMap = tagMapper.selectBatchIds(tagIds).stream()
                .collect(Collectors.toMap(Tag::getId, tag -> tag));
        Map<Long, List<Tag>> result = new HashMap<>();
        for (VideoTag link : links) {
            Tag tag = tagMap.get(link.getTagId());
            if (tag != null) {
                result.computeIfAbsent(link.getVideoId(), key -> new ArrayList<>()).add(tag);
            }
        }
        result.values().forEach(tags -> tags.sort(TAG_ORDER));
        return result;
    }

    /**
     * 覆盖视频的内容标签，风险标签由审核流程维护，不在此处删除。
     */
    @Transactional
    public void bindContentTags(Long videoId, List<Long> tagIds) {
        List<Long> requested = distinctIds(tagIds);
        List<Tag> tags = requested.isEmpty() ? List.of() : requireTags(requested, Tag.TYPE_CONTENT, true);

        List<VideoTag> existing = videoTagMapper.selectList(new LambdaQueryWrapper<VideoTag>()
                .eq(VideoTag::getVideoId, videoId));
        if (!existing.isEmpty()) {
            Set<Long> existingTagIds = existing.stream().map(VideoTag::getTagId).collect(Collectors.toSet());
            Map<Long, Tag> existingTags = tagMapper.selectBatchIds(existingTagIds).stream()
                    .collect(Collectors.toMap(Tag::getId, tag -> tag));
            List<Long> contentIds = existing.stream()
                    .filter(link -> {
                        Tag tag = existingTags.get(link.getTagId());
                        return tag != null && Tag.TYPE_CONTENT.equals(tag.getType());
                    })
                    .map(VideoTag::getTagId)
                    .toList();
            if (!contentIds.isEmpty()) {
                videoTagMapper.delete(new LambdaQueryWrapper<VideoTag>()
                        .eq(VideoTag::getVideoId, videoId)
                        .in(VideoTag::getTagId, contentIds));
            }
        }

        insertLinks(videoId, tags);
    }

    /**
     * 按名称查找启用的风险标签，用于机器审核命中项映射。
     */
    public List<Tag> findRiskTagsByNames(Collection<String> names) {
        if (names == null || names.isEmpty()) {
            return List.of();
        }
        Set<String> distinct = names.stream()
                .filter(StringUtils::hasText)
                .collect(Collectors.toSet());
        if (distinct.isEmpty()) {
            return List.of();
        }
        return tagMapper.selectList(new LambdaQueryWrapper<Tag>()
                .eq(Tag::getType, Tag.TYPE_RISK)
                .eq(Tag::getStatus, 1)
                .in(Tag::getName, distinct));
    }

    /**
     * 上传前校验内容标签，避免视频写入后才发现标签非法。
     */
    public List<Tag> validateContentTags(List<Long> tagIds) {
        List<Long> requested = distinctIds(tagIds);
        return requested.isEmpty() ? List.of() : requireTags(requested, Tag.TYPE_CONTENT, true);
    }

    /**
     * 校验驳回时必须选择至少一个有效的风险标签。
     */
    public List<Tag> validateRiskTags(List<Long> tagIds) {
        List<Long> requested = distinctIds(tagIds);
        if (requested.isEmpty()) {
            throw new IllegalArgumentException("驳回时必须选择至少一个风险标签");
        }
        return requireTags(requested, Tag.TYPE_RISK, true);
    }

    @Transactional
    public void bindRiskTags(Long videoId, List<Tag> tags) {
        insertLinks(videoId, tags);
    }

    private void insertLinks(Long videoId, List<Tag> tags) {
        if (tags.isEmpty()) {
            return;
        }
        Set<Long> linked = videoTagMapper.selectList(new LambdaQueryWrapper<VideoTag>()
                        .eq(VideoTag::getVideoId, videoId))
                .stream()
                .map(VideoTag::getTagId)
                .collect(Collectors.toSet());
        for (Tag tag : tags) {
            if (linked.contains(tag.getId())) {
                continue;
            }
            VideoTag link = new VideoTag();
            link.setVideoId(videoId);
            link.setTagId(tag.getId());
            videoTagMapper.insert(link);
        }
    }

    private List<Tag> requireTags(List<Long> ids, String expectedType, boolean mustBeEnabled) {
        List<Tag> tags = tagMapper.selectBatchIds(ids);
        if (tags.size() != ids.size()) {
            throw new IllegalArgumentException("标签不存在或已删除");
        }
        for (Tag tag : tags) {
            if (!expectedType.equals(tag.getType())) {
                throw new IllegalArgumentException("标签类型不匹配: " + tag.getName());
            }
            if (mustBeEnabled && !Integer.valueOf(1).equals(tag.getStatus())) {
                throw new IllegalArgumentException("标签已停用: " + tag.getName());
            }
        }
        return tags.stream().sorted(TAG_ORDER).toList();
    }

    private Tag requireTag(Long id) {
        Tag tag = tagMapper.selectById(id);
        if (tag == null) {
            throw new IllegalArgumentException("标签不存在: " + id);
        }
        return tag;
    }

    private void ensureUnique(String type, String name, Long excludeId) {
        Long count = tagMapper.selectCount(new LambdaQueryWrapper<Tag>()
                .eq(Tag::getType, type)
                .eq(Tag::getName, name)
                .ne(excludeId != null, Tag::getId, excludeId));
        if (count != null && count > 0) {
            throw new IllegalArgumentException("同类型标签已存在: " + name);
        }
    }

    private String requireType(String type) {
        if (!StringUtils.hasText(type)) {
            throw new IllegalArgumentException("标签类型不能为空");
        }
        return normalizeType(type);
    }

    private String normalizeType(String type) {
        String normalized = type.trim().toUpperCase();
        if (!TYPES.contains(normalized)) {
            throw new IllegalArgumentException("标签类型必须是 CONTENT 或 RISK");
        }
        return normalized;
    }

    private String requireName(String name) {
        if (!StringUtils.hasText(name)) {
            throw new IllegalArgumentException("标签名称不能为空");
        }
        String trimmed = name.trim();
        if (trimmed.length() > 64) {
            throw new IllegalArgumentException("标签名称过长");
        }
        return trimmed;
    }

    private String requireGroupCode(String groupCode) {
        if (!StringUtils.hasText(groupCode)) {
            throw new IllegalArgumentException("标签分组不能为空");
        }
        String trimmed = groupCode.trim().toUpperCase();
        if (trimmed.length() > 32) {
            throw new IllegalArgumentException("标签分组编码过长");
        }
        return trimmed;
    }

    private String normalizeSeverity(String type, String severity) {
        if (Tag.TYPE_CONTENT.equals(type)) {
            return null;
        }
        if (!StringUtils.hasText(severity)) {
            throw new IllegalArgumentException("风险标签必须设置风险等级");
        }
        String normalized = severity.trim().toUpperCase();
        if (!SEVERITIES.contains(normalized)) {
            throw new IllegalArgumentException("风险等级必须是 BLOCK/HIGH/MEDIUM/LOW");
        }
        return normalized;
    }

    private int normalizeStatus(Integer status) {
        if (status == null) {
            return 1;
        }
        if (status != 0 && status != 1) {
            throw new IllegalArgumentException("状态只能是 1 或 0");
        }
        return status;
    }

    private List<Long> distinctIds(List<Long> tagIds) {
        if (tagIds == null) {
            return List.of();
        }
        return tagIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .toList();
    }
}
