package com.high.category.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.high.category.dto.CategoryNode;
import com.high.category.dto.CategorySaveRequest;
import com.high.category.entity.Category;
import com.high.category.mapper.CategoryMapper;
import com.high.video.entity.Video;
import com.high.video.mapper.VideoMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 分类管理：树形查询走 Redis 缓存，变更时删除缓存。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CategoryService {

    static final String CACHE_KEY = "category:tree";
    private static final Duration CACHE_TTL = Duration.ofMinutes(30);
    private static final long ROOT_PARENT_ID = 0L;

    private final CategoryMapper categoryMapper;
    private final VideoMapper videoMapper;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 树形查询：优先读 Redis，未命中时查库、组树并回填缓存。
     */
    public List<CategoryNode> tree() {
        String cached = redisTemplate.opsForValue().get(CACHE_KEY);
        if (StringUtils.hasText(cached)) {
            try {
                return objectMapper.readValue(cached, new TypeReference<List<CategoryNode>>() {
                });
            } catch (Exception e) {
                log.warn("读取分类树缓存失败，回源数据库", e);
            }
        }

        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getStatus, 1)
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId));
        List<CategoryNode> tree = buildTree(categories);

        try {
            redisTemplate.opsForValue().set(CACHE_KEY, objectMapper.writeValueAsString(tree), CACHE_TTL);
        } catch (Exception e) {
            log.warn("写入分类树缓存失败", e);
        }
        return tree;
    }

    public List<Category> listAll() {
        return categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .orderByAsc(Category::getParentId)
                .orderByAsc(Category::getSort)
                .orderByAsc(Category::getId));
    }

    public Category create(CategorySaveRequest request) {
        String name = validateName(request);
        Long parentId = normalizeParentId(request.getParentId());
        Category parent = loadParent(parentId);

        Category category = new Category();
        category.setParentId(parentId);
        category.setName(name);
        category.setLevel(parent == null ? 1 : parent.getLevel() + 1);
        category.setSort(request.getSort() == null ? 0 : request.getSort());
        category.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        categoryMapper.insert(category);

        evictCache();
        return category;
    }

    public Category update(Long id, CategorySaveRequest request) {
        Category category = requireCategory(id);
        String name = validateName(request);
        Long parentId = normalizeParentId(request.getParentId());
        if (parentId.equals(id)) {
            throw new IllegalArgumentException("父分类不能是自己");
        }
        ensureNoCycle(id, parentId);
        Category parent = loadParent(parentId);

        category.setParentId(parentId);
        category.setName(name);
        category.setLevel(parent == null ? 1 : parent.getLevel() + 1);
        if (request.getSort() != null) {
            category.setSort(request.getSort());
        }
        if (request.getStatus() != null) {
            category.setStatus(request.getStatus());
        }
        categoryMapper.updateById(category);

        evictCache();
        return category;
    }

    public void delete(Long id) {
        requireCategory(id);

        Long children = categoryMapper.selectCount(new LambdaQueryWrapper<Category>()
                .eq(Category::getParentId, id));
        if (children != null && children > 0) {
            throw new IllegalArgumentException("请先删除子分类");
        }

        Long videos = videoMapper.selectCount(new LambdaQueryWrapper<Video>()
                .eq(Video::getCategoryId, id));
        if (videos != null && videos > 0) {
            throw new IllegalArgumentException("该分类下还有视频，不能删除");
        }

        categoryMapper.deleteById(id);
        evictCache();
    }

    void evictCache() {
        redisTemplate.delete(CACHE_KEY);
    }

    private List<CategoryNode> buildTree(List<Category> categories) {
        Map<Long, CategoryNode> nodes = new LinkedHashMap<>();
        for (Category category : categories) {
            nodes.put(category.getId(), toNode(category));
        }

        List<CategoryNode> roots = new ArrayList<>();
        for (Category category : categories) {
            CategoryNode node = nodes.get(category.getId());
            Long parentId = normalizeParentId(category.getParentId());
            if (parentId == ROOT_PARENT_ID || !nodes.containsKey(parentId)) {
                roots.add(node);
            } else {
                nodes.get(parentId).getChildren().add(node);
            }
        }

        sortNodes(roots);
        return roots;
    }

    private void sortNodes(List<CategoryNode> nodes) {
        nodes.sort(Comparator.comparingInt(node -> node.getSort() == null ? 0 : node.getSort()));
        for (CategoryNode node : nodes) {
            sortNodes(node.getChildren());
        }
    }

    private CategoryNode toNode(Category category) {
        CategoryNode node = new CategoryNode();
        node.setId(category.getId());
        node.setParentId(category.getParentId());
        node.setName(category.getName());
        node.setLevel(category.getLevel());
        node.setSort(category.getSort());
        return node;
    }

    private String validateName(CategorySaveRequest request) {
        if (request == null || !StringUtils.hasText(request.getName())) {
            throw new IllegalArgumentException("分类名称不能为空");
        }
        return request.getName().trim();
    }

    private Long normalizeParentId(Long parentId) {
        return parentId == null ? ROOT_PARENT_ID : parentId;
    }

    private Category loadParent(Long parentId) {
        if (parentId == ROOT_PARENT_ID) {
            return null;
        }
        return requireCategory(parentId);
    }

    private Category requireCategory(Long id) {
        Category category = categoryMapper.selectById(id);
        if (category == null) {
            throw new IllegalArgumentException("分类不存在: " + id);
        }
        return category;
    }

    private void ensureNoCycle(Long id, Long parentId) {
        Long current = parentId;
        Set<Long> visited = new HashSet<>();
        while (current != null && current != ROOT_PARENT_ID) {
            if (current.equals(id)) {
                throw new IllegalArgumentException("不能把分类移动到自己的子分类下");
            }
            if (!visited.add(current)) {
                break;
            }
            Category parent = categoryMapper.selectById(current);
            if (parent == null) {
                break;
            }
            current = parent.getParentId();
        }
    }
}
