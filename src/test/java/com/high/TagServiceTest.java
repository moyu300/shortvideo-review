package com.high;

import com.high.tag.dto.TagSaveRequest;
import com.high.tag.entity.Tag;
import com.high.tag.mapper.TagMapper;
import com.high.tag.mapper.VideoTagMapper;
import com.high.tag.service.TagService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TagServiceTest {

    private TagMapper tagMapper;
    private VideoTagMapper videoTagMapper;
    private TagService tagService;

    @BeforeEach
    void setUp() {
        tagMapper = mock(TagMapper.class);
        videoTagMapper = mock(VideoTagMapper.class);
        tagService = new TagService(tagMapper, videoTagMapper);
    }

    @Test
    @DisplayName("新增内容标签：默认启用、无风险等级")
    void createContentTag() {
        when(tagMapper.selectCount(any())).thenReturn(0L);
        TagSaveRequest request = new TagSaveRequest();
        request.setType("content");
        request.setGroupCode("topic");
        request.setName(" 美食 ");
        request.setSeverity("HIGH");

        Tag tag = tagService.create(request);

        assertEquals(Tag.TYPE_CONTENT, tag.getType());
        assertEquals("TOPIC", tag.getGroupCode());
        assertEquals("美食", tag.getName());
        assertNull(tag.getSeverity());
        assertEquals(1, tag.getStatus());
        assertEquals(0, tag.getSort());

        ArgumentCaptor<Tag> captor = ArgumentCaptor.forClass(Tag.class);
        verify(tagMapper).insert(captor.capture());
        assertEquals("美食", captor.getValue().getName());
    }

    @Test
    @DisplayName("新增风险标签：缺少风险等级拒绝")
    void riskTagRequiresSeverity() {
        TagSaveRequest request = new TagSaveRequest();
        request.setType("RISK");
        request.setGroupCode("ILLEGAL");
        request.setName("涉黄低俗");

        assertThrows(IllegalArgumentException.class, () -> tagService.create(request));
        verifyNoInteractions(tagMapper);
    }

    @Test
    @DisplayName("标签列表：不传类型时查询全部")
    void listAllowsMissingType() {
        when(tagMapper.selectList(any())).thenReturn(List.of());

        List<Tag> tags = tagService.list(null, null);

        assertEquals(0, tags.size());
        verify(tagMapper).selectList(any());
    }

    @Test
    @DisplayName("驳回校验：空风险标签拒绝")
    void validateRiskTagsRejectsEmpty() {
        assertThrows(IllegalArgumentException.class, () -> tagService.validateRiskTags(List.of()));
        verifyNoInteractions(tagMapper);
    }

    @Test
    @DisplayName("驳回校验：内容标签不能作为风险标签")
    void validateRiskTagsRejectsContentTag() {
        Tag contentTag = tag(200L, Tag.TYPE_CONTENT, "美食");
        when(tagMapper.selectBatchIds(List.of(200L))).thenReturn(List.of(contentTag));

        assertThrows(IllegalArgumentException.class, () -> tagService.validateRiskTags(List.of(200L)));
    }

    @Test
    @DisplayName("上传校验：风险标签不能作为内容标签")
    void validateContentTagsRejectsRiskTag() {
        Tag riskTag = tag(300L, Tag.TYPE_RISK, "涉黄低俗");
        when(tagMapper.selectBatchIds(List.of(300L))).thenReturn(List.of(riskTag));

        assertThrows(IllegalArgumentException.class, () -> tagService.validateContentTags(List.of(300L)));
    }

    @Test
    @DisplayName("删除标签：先清理视频关联")
    void deleteRemovesVideoLinks() {
        when(tagMapper.selectById(300L)).thenReturn(tag(300L, Tag.TYPE_RISK, "涉黄低俗"));

        tagService.delete(300L);

        verify(videoTagMapper).delete(any());
        verify(tagMapper).deleteById(300L);
    }

    private Tag tag(Long id, String type, String name) {
        Tag tag = new Tag();
        tag.setId(id);
        tag.setType(type);
        tag.setName(name);
        tag.setStatus(1);
        return tag;
    }
}
