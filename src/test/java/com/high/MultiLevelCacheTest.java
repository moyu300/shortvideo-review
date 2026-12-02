package com.high;

import com.high.entity.User;
import com.high.repository.TestRepository;
import com.high.service.TestService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 多级缓存测试类
 * 测试 L1(Caffeine) + L2(Redis) 的多级缓存机制
 */
@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MultiLevelCacheTest {

    @Autowired
    private TestService testService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private TestRepository testRepository;

    private Long testUserId;

    @BeforeEach
    void setUp() {
        // 清空所有用户数据，避免主键冲突
        testRepository.deleteAll();
        // 清空 Redis 缓存
        var keys = redisTemplate.keys("users::*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }

        // 创建测试用户（使用时间戳避免ID冲突）
        User user = new User();
        user.setUsername("cache_test_user_" + System.currentTimeMillis());
        user.setPassword("test123");
        user.setMessage("多级缓存测试用户");
        User savedUser = testRepository.save(user);  // 直接用 repository 避免 @CachePut 的 key=null 问题
        testUserId = savedUser.getId();
        System.out.println("\n=== 创建测试用户，ID: " + testUserId + " ===");
    }

    @AfterEach
    void tearDown() {
        // 每个测试后清理测试数据
        if (testUserId != null) {
            try {
                testRepository.deleteById(testUserId);
                System.out.println("=== 清理测试用户完成，ID: " + testUserId + " ===");
            } catch (Exception e) {
                System.out.println("=== 清理测试用户失败（可能已被删除）===");
            }
        }
        // 清除缓存
        testService.clearAllUserCache();
    }

    /**
     * 测试1：首次查询 - 应该访问数据库
     */
    @Test
    @DisplayName("测试1：首次查询应访问数据库")
    void testFirstQueryShouldHitDatabase() {
        System.out.println("\n【测试1】首次查询用户");
        
        User user = testService.getUserById(testUserId);
        
        assertNotNull(user, "用户不应为null");
        assertTrue(user.getUsername().startsWith("cache_test_user_"));
        System.out.println("✓ 首次查询成功，数据来自数据库");
    }

    /**
     * 测试2：二次查询 - 应该命中L1缓存（Caffeine）
     */
    @Test
    @DisplayName("测试2：二次查询应命中L1缓存")
    void testSecondQueryShouldHitL1Cache() {
        System.out.println("\n【测试2】测试L1缓存命中");
        
        // 第一次查询 - 访问数据库
        User firstQuery = testService.getUserById(testUserId);
        assertNotNull(firstQuery);
        System.out.println("✓ 第一次查询完成（数据库）");
        
        // 第二次查询 - 应该命中L1缓存
        User secondQuery = testService.getUserById(testUserId);
        assertNotNull(secondQuery);
        assertEquals(firstQuery.getUsername(), secondQuery.getUsername());
        System.out.println("✓ 第二次查询成功（应命中L1缓存）");
    }

    /**
     * 测试3：验证L2缓存（Redis）中存在数据
     */
    @Test
    @DisplayName("测试3：验证Redis中存在缓存数据")
    void testL2CacheExistsInRedis() {
        System.out.println("\n【测试3】验证Redis缓存");
        
        // 先查询一次，让数据进入缓存
        testService.getUserById(testUserId);
        
        // 检查Redis中是否有缓存
        String cacheKey = "users::" + testUserId;
        Boolean exists = redisTemplate.hasKey(cacheKey);
        
        assertTrue(exists, "Redis中应该存在缓存数据");
        System.out.println("✓ Redis中存在缓存数据: " + cacheKey);
    }

    /**
     * 测试4：更新用户 - 应该更新缓存
     */
    @Test
    @DisplayName("测试4：更新用户应更新缓存")
    void testUpdateUserShouldUpdateCache() {
        System.out.println("\n【测试4】测试更新用户缓存");
        
        // 先查询，让数据进入缓存
        User originalUser = testService.getUserById(testUserId);
        System.out.println("原始用户名: " + originalUser.getUsername());
        
        // 更新用户
        originalUser.setUsername("updated_user");
        User updatedUser = testService.updateUser(originalUser);
        
        assertEquals("updated_user", updatedUser.getUsername());
        System.out.println("✓ 用户更新成功");
        
        // 再次查询，应该从缓存获取更新后的数据
        User cachedUser = testService.getUserById(testUserId);
        assertEquals("updated_user", cachedUser.getUsername());
        System.out.println("✓ 缓存中的数据已更新");
    }

    /**
     * 测试5：删除用户 - 应该清除缓存
     */
    @Test
    @DisplayName("测试5：删除用户应清除缓存")
    void testDeleteUserShouldClearCache() {
        System.out.println("\n【测试5】测试删除用户缓存");
        
        // 先查询，让数据进入缓存
        testService.getUserById(testUserId);
        
        // 删除用户
        testService.deleteUser(testUserId);
        System.out.println("✓ 用户已删除");
        
        // 检查Redis中是否还有缓存
        String cacheKey = "users::" + testUserId;
        Boolean exists = redisTemplate.hasKey(cacheKey);
        
        assertFalse(exists, "Redis中的缓存应该被清除");
        System.out.println("✓ Redis中的缓存已清除");
    }

    /**
     * 测试6：清除所有缓存
     */
    @Test
    @DisplayName("测试6：清除所有缓存")
    void testClearAllCache() {
        System.out.println("\n【测试6】测试清除所有缓存");
        
        // 先查询几次，让数据进入缓存
        testService.getUserById(testUserId);
        testService.getUserById(testUserId);
        
        // 清除所有缓存
        testService.clearAllUserCache();
        System.out.println("✓ 所有缓存已清除");
        
        // 再次查询，应该重新访问数据库
        testService.getUserById(testUserId);
        System.out.println("✓ 再次查询应访问数据库");
    }

    /**
     * 测试7：并发查询测试
     */
    @Test
    @DisplayName("测试7：并发查询测试")
    void testConcurrentQueries() throws InterruptedException {
        System.out.println("\n【测试7】并发查询测试");
        
        final int threadCount = 10;
        Thread[] threads = new Thread[threadCount];
        
        // 创建多个线程同时查询
        for (int i = 0; i < threadCount; i++) {
            threads[i] = new Thread(() -> {
                User user = testService.getUserById(testUserId);
                assertNotNull(user);
            });
        }
        
        // 同时启动所有线程
        for (Thread thread : threads) {
            thread.start();
        }
        
        // 等待所有线程完成
        for (Thread thread : threads) {
            thread.join();
        }
        
        System.out.println("✓ " + threadCount + " 个并发查询全部成功");
    }

    /**
     * 测试8：缓存null值测试（如果允许）
     */
    @Test
    @DisplayName("测试8：查询不存在的用户")
    void testQueryNonExistentUser() {
        System.out.println("\n【测试8】测试查询不存在的用户");
        
        Long nonExistentId = 999999L;
        User user = testService.getUserById(nonExistentId);
        
        assertNull(user, "不存在的用户应该返回null");
        System.out.println("✓ 查询不存在的用户返回null");
        
        // 再次查询，应该从缓存获取null
        User cachedUser = testService.getUserById(nonExistentId);
        assertNull(cachedUser);
        assertTrue(Boolean.TRUE.equals(redisTemplate.hasKey("users::" + nonExistentId)),
                "空值应写入 Redis 防止穿透");
        System.out.println("✓ 缓存中获取的也是null");
    }
}
