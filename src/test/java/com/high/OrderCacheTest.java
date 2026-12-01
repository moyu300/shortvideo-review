package com.high;

import com.high.entity.Order;
import com.high.repository.OrderRepository;
import com.high.service.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 订单多级缓存测试
 * <p>
 * 每个用例自己造数据、自己清缓存，不依赖用例之间的执行顺序。
 * 验证点：L1 命中、L2 回填、@CachePut 覆盖、列表缓存失效、删除清理、缓存穿透。
 */
@SpringBootTest
@ActiveProfiles("test")
class OrderCacheTest {

    private static final Long USER_ID = 1L;
    private static final Integer STATUS_UNPAID = 0;
    private static final Integer STATUS_PAID = 1;

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    /** 单独注入 L1，用来模拟「本地缓存过期/被清掉」的场景 */
    @Autowired
    @Qualifier("caffeineCacheManager")
    private CacheManager caffeineCacheManager;

    private Long orderId;
    private String orderNo;

    @BeforeEach
    void setUp() {
        orderService.clearAllOrdersCache();
        orderRepository.deleteAll();
        clearRedisOrderKeys();

        // 直接走 repository 落库，避免经过缓存
        Order order = new Order();
        order.setOrderNo("TEST-" + UUID.randomUUID());
        order.setUserId(USER_ID);
        order.setProductName("测试商品");
        order.setAmount(new BigDecimal("6999.00"));
        order.setStatus(STATUS_UNPAID);
        Order saved = orderRepository.save(order);

        orderId = saved.getId();
        orderNo = saved.getOrderNo();
    }

    @AfterEach
    void tearDown() {
        orderService.clearAllOrdersCache();
        orderRepository.deleteAll();
        clearRedisOrderKeys();
    }

    @Test
    @DisplayName("测试1：首次查询落库，第二次命中 L1 不再查库")
    void testL1CacheHit() {
        Order first = orderService.getById(orderId);
        assertNotNull(first);
        assertEquals("测试商品", first.getProductName());

        // 绕过缓存直接改库：如果第二次查询还返回旧值，说明它根本没查库
        updateProductNameInDb("被直接改掉的商品名");

        Order second = orderService.getById(orderId);
        assertEquals("测试商品", second.getProductName(),
                "第二次查询应命中 L1 缓存，不应读到数据库的新值");
    }

    @Test
    @DisplayName("测试2：L1 失效后从 L2(Redis) 命中，并回填 L1")
    void testL2CacheHitAndBackfill() {
        Order loaded = orderService.getById(orderId);
        LocalDateTime expectedCreateTime = loaded.getCreateTime();

        assertTrue(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_ORDER, orderId))),
                "数据应已写入 Redis");

        // 单独清掉 L1，模拟本地缓存过期
        evictL1(OrderService.CACHE_ORDER, orderId);
        updateProductNameInDb("被直接改掉的商品名");

        Order fromRedis = orderService.getById(orderId);
        assertEquals("测试商品", fromRedis.getProductName(),
                "L1 已失效，但 L2 仍有缓存，不应读到数据库的新值");

        // 验证 LocalDateTime 经过 Redis 序列化后没有丢精度（JavaTimeModule 修复的回归测试）
        assertNotNull(fromRedis.getCreateTime(), "Redis 回读的时间字段不应为 null");
        assertEquals(expectedCreateTime, fromRedis.getCreateTime(), "时间字段经过 Redis 往返后应保持一致");

        // 验证 L1 已被回填
        assertNotNull(caffeineCacheManager.getCache(OrderService.CACHE_ORDER).get(orderId),
                "L2 命中后应回填 L1");
    }

    @Test
    @DisplayName("测试3：按订单号查询走独立缓存")
    void testCacheByOrderNo() {
        Order byNo = orderService.getByOrderNo(orderNo);
        assertNotNull(byNo);
        assertEquals(orderId, byNo.getId());

        assertTrue(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_ORDER_NO, orderNo))),
                "订单号维度的缓存应写入 Redis");
    }

    @Test
    @DisplayName("测试4：更新走 @CachePut，缓存里直接变成新值")
    void testUpdateStatusReplacesCache() {
        orderService.getById(orderId);

        Order updated = orderService.updateStatus(orderId, STATUS_PAID);
        assertEquals(STATUS_PAID, updated.getStatus());

        Order cached = orderService.getById(orderId);
        assertEquals(STATUS_PAID, cached.getStatus(), "缓存应被 @CachePut 覆盖为新状态");

        // 再直接改库，仍读到缓存中的新状态，说明没查库
        updateStatusInDb(STATUS_UNPAID);
        assertEquals(STATUS_PAID, orderService.getById(orderId).getStatus(),
                "更新后应命中缓存，而不是读数据库");
    }

    @Test
    @DisplayName("测试5：更新后用户订单列表缓存失效，不会读到脏数据")
    void testUserOrderListCacheEvictedOnUpdate() {
        List<Order> before = orderService.listByUserId(USER_ID);
        assertEquals(1, before.size());
        assertEquals(STATUS_UNPAID, before.get(0).getStatus());

        orderService.updateStatus(orderId, STATUS_PAID);

        List<Order> after = orderService.listByUserId(USER_ID);
        assertEquals(STATUS_PAID, after.get(0).getStatus(),
                "列表缓存应被清掉，重新查询拿到最新状态");
    }

    @Test
    @DisplayName("测试6：新增订单后该用户的列表缓存失效")
    void testCreateEvictsUserOrderList() {
        orderService.listByUserId(USER_ID);
        assertTrue(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_USER_ORDERS, USER_ID))),
                "列表缓存应已写入 Redis");

        Order extra = new Order();
        extra.setUserId(USER_ID);
        extra.setProductName("新增商品");
        extra.setAmount(new BigDecimal("1.00"));
        extra.setStatus(STATUS_UNPAID);
        orderService.create(extra);

        List<Order> after = orderService.listByUserId(USER_ID);
        assertEquals(2, after.size(), "列表缓存应已失效，能查到新增的订单");
    }

    @Test
    @DisplayName("测试7：删除订单会清掉三个维度的缓存")
    void testDeleteEvictsAllCacheEntries() {
        orderService.getById(orderId);
        orderService.getByOrderNo(orderNo);
        orderService.listByUserId(USER_ID);

        assertTrue(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_ORDER, orderId))));
        assertTrue(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_ORDER_NO, orderNo))));
        assertTrue(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_USER_ORDERS, USER_ID))));

        orderService.delete(orderId);

        assertFalse(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_ORDER, orderId))),
                "按ID的缓存应被清除");
        assertFalse(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_ORDER_NO, orderNo))),
                "按订单号的缓存应被清除");
        assertFalse(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_USER_ORDERS, USER_ID))),
                "按用户的列表缓存应被清除");

        assertNull(orderService.getById(orderId), "订单已删除，应返回 null");
    }

    @Test
    @DisplayName("测试8：查询不存在的订单会穿透到数据库（null 不入缓存）")
    void testCachePenetrationOnMissingOrder() {
        Long missingId = 999999L;

        assertNull(orderService.getById(missingId));
        assertNull(orderService.getById(missingId));

        assertFalse(Boolean.TRUE.equals(redisTemplate.hasKey(redisKey(OrderService.CACHE_ORDER, missingId))),
                "null 值不会被缓存，所以每次都会打到数据库");
    }

    private void updateProductNameInDb(String productName) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setProductName(productName);
        orderRepository.save(order);
    }

    private void updateStatusInDb(Integer status) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(status);
        orderRepository.save(order);
    }

    private void evictL1(String cacheName, Object key) {
        var l1 = caffeineCacheManager.getCache(cacheName);
        assertNotNull(l1, "L1 缓存 " + cacheName + " 应存在");
        l1.evict(key);
    }

    private String redisKey(String cacheName, Object key) {
        return cacheName + "::" + key;
    }

    /** RedisCache 用 cacheName + "::" 作前缀，这里按前缀扫一遍清干净 */
    private void clearRedisOrderKeys() {
        Set<String> keys = redisTemplate.keys("order*::*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }
}
