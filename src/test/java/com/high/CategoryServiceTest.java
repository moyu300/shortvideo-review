package com.high;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.high.category.dto.CategoryNode;
import com.high.category.dto.CategorySaveRequest;
import com.high.category.entity.Category;
import com.high.category.mapper.CategoryMapper;
import com.high.category.service.CategoryService;
import com.high.video.mapper.VideoMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CategoryServiceTest {

    private static final String CACHE_KEY = "category:tree";

    private CategoryMapper categoryMapper;
    private VideoMapper videoMapper;
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private ObjectMapper objectMapper;
    private CategoryService categoryService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        categoryMapper = mock(CategoryMapper.class);
        videoMapper = mock(VideoMapper.class);
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        objectMapper = new ObjectMapper();
        categoryService = new CategoryService(categoryMapper, videoMapper, redisTemplate, objectMapper);
    }

    @Test
    @DisplayName("缓存未命中：查库组树并回填")
    void treeBuildsAndCachesOnMiss() {
        when(valueOps.get(CACHE_KEY)).thenReturn(null);
        Category rootA = category(1L, 0L, "A", 1, 1);
        Category rootB = category(2L, 0L, "B", 1, 0);
        Category childOfA = category(3L, 1L, "A-1", 2, 0);
        when(categoryMapper.selectList(any())).thenReturn(List.of(rootA, rootB, childOfA));

        List<CategoryNode> tree = categoryService.tree();

        assertEquals(2, tree.size());
        assertEquals(2L, tree.get(0).getId(), "sort 小的排在前面");
        assertEquals(1L, tree.get(1).getId());
        assertEquals(1, tree.get(1).getChildren().size());
        assertEquals(3L, tree.get(1).getChildren().get(0).getId());
        verify(valueOps).set(eq(CACHE_KEY), anyString(), eq(Duration.ofMinutes(30)));
    }

    @Test
    @DisplayName("缓存命中：不查数据库")
    void treeReturnsCachedValueWithoutDbQuery() throws Exception {
        CategoryNode cached = new CategoryNode();
        cached.setId(1L);
        cached.setName("cached");
        when(valueOps.get(CACHE_KEY)).thenReturn(objectMapper.writeValueAsString(List.of(cached)));

        List<CategoryNode> tree = categoryService.tree();

        assertEquals(1, tree.size());
        assertEquals("cached", tree.get(0).getName());
        verifyNoInteractions(categoryMapper);
    }

    @Test
    @DisplayName("新增分类：删除树缓存")
    void createEvictsCache() {
        CategorySaveRequest request = new CategorySaveRequest();
        request.setName("  电影  ");
        request.setParentId(0L);
        doAnswer(invocation -> {
            Category category = invocation.getArgument(0);
            category.setId(10L);
            return 1;
        }).when(categoryMapper).insert(any(Category.class));

        Category created = categoryService.create(request);

        assertEquals("电影", created.getName());
        assertEquals(1, created.getLevel());
        verify(redisTemplate).delete(CACHE_KEY);
    }

    @Test
    @DisplayName("删除分类：有子分类时拒绝")
    void deleteRejectsWhenChildrenExist() {
        when(categoryMapper.selectById(1L)).thenReturn(category(1L, 0L, "A", 1, 0));
        when(categoryMapper.selectCount(any())).thenReturn(1L);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> categoryService.delete(1L));

        assertTrue(ex.getMessage().contains("子分类"));
        verify(redisTemplate, never()).delete(anyString());
    }

    @Test
    @DisplayName("修改分类：不能移动到自己的子分类下")
    void updateRejectsMovingUnderDescendant() {
        Category root = category(1L, 0L, "A", 1, 0);
        Category child = category(2L, 1L, "A-1", 2, 0);
        when(categoryMapper.selectById(1L)).thenReturn(root);
        when(categoryMapper.selectById(2L)).thenReturn(child);

        CategorySaveRequest request = new CategorySaveRequest();
        request.setName("A");
        request.setParentId(2L);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> categoryService.update(1L, request));

        assertTrue(ex.getMessage().contains("子分类"));
        verify(categoryMapper, never()).updateById(any(Category.class));
        verify(redisTemplate, never()).delete(anyString());
    }

    private Category category(Long id, Long parentId, String name, int level, int sort) {
        Category category = new Category();
        category.setId(id);
        category.setParentId(parentId);
        category.setName(name);
        category.setLevel(level);
        category.setSort(sort);
        category.setStatus(1);
        return category;
    }
}
