package com.high.service;

import com.high.entity.Order;
import com.high.repository.OrderRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 订单服务（缓存测试用）
 * <p>
 * 故意按三个维度分别建缓存，方便观察「同一份数据、多个缓存入口」时如何保证一致性：
 * order       -> key = id
 * order:no    -> key = orderNo
 * order:user  -> key = userId（列表）
 */
@Service
public class OrderService {

    public static final String CACHE_ORDER = "order";
    public static final String CACHE_ORDER_NO = "order:no";
    public static final String CACHE_USER_ORDERS = "order:user";

    private final OrderRepository orderRepository;
    private final AtomicLong dbLoadCount = new AtomicLong();

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    /** 测试用：统计 getById 实际查询数据库的次数，用于验证单飞回源 */
    public long getDbLoadCount() {
        return dbLoadCount.get();
    }

    public void resetDbLoadCount() {
        dbLoadCount.set(0);
    }

    /**
     * 按ID查询：第一次走数据库，之后 L1(Caffeine) -> L2(Redis)
     * sync = true 走 MultiLevelCache#get(key, Callable)，热点 key 并发回源只查一次库。
     * 查不到时缓存空值，避免同一个不存在的 ID 反复打到数据库。
     */
    @Cacheable(value = CACHE_ORDER, key = "#id", sync = true)
    public Order getById(Long id) {
        dbLoadCount.incrementAndGet();
        System.out.println("[DB查询] t_order where id = " + id);
        return orderRepository.findById(id).orElse(null);
    }

    /**
     * 按订单号查询：换个 key，命中同一个缓存名之外的另一块空间
     */
    @Cacheable(value = CACHE_ORDER_NO, key = "#orderNo")
    public Order getByOrderNo(String orderNo) {
        System.out.println("[DB查询] t_order where order_no = " + orderNo);
        return orderRepository.findByOrderNo(orderNo).orElse(null);
    }

    /**
     * 按用户查询列表：列表缓存，写入/删除时必须清掉
     */
    @Cacheable(value = CACHE_USER_ORDERS, key = "#userId")
    public List<Order> listByUserId(Long userId) {
        System.out.println("[DB查询] t_order where user_id = " + userId);
        return orderRepository.findByUserIdOrderByIdDesc(userId);
    }

    /**
     * 全量查询：故意不加缓存，用来对比"有缓存"和"没缓存"的耗时
     */
    public List<Order> listAll() {
        System.out.println("[DB查询] t_order 全表");
        return orderRepository.findAll();
    }

    /**
     * 新增订单：失效该用户的列表缓存，以及可能存在的该 ID 负数缓存
     */
    @Caching(evict = {
            @CacheEvict(value = CACHE_ORDER, key = "#result.id"),
            @CacheEvict(value = CACHE_USER_ORDERS, key = "#result.userId")
    })
    public Order create(Order order) {
        if (order.getOrderNo() == null || order.getOrderNo().isBlank()) {
            order.setOrderNo(generateOrderNo());
        }
        System.out.println("[DB写入] 新增订单 userId = " + order.getUserId());
        return orderRepository.save(order);
    }

    /**
     * 修改订单状态：三个维度的缓存全部失效。
     * 统一走 evict 而不是 @CachePut，保证「删除共享 L2」完成后才广播通知其他实例清 L1，
     * 下一次读取回源拿到最新数据，不会出现跨实例旧值。
     */
    @Caching(evict = {
            @CacheEvict(value = CACHE_ORDER, key = "#result.id"),
            @CacheEvict(value = CACHE_ORDER_NO, key = "#result.orderNo"),
            @CacheEvict(value = CACHE_USER_ORDERS, key = "#result.userId")
    })
    public Order updateStatus(Long id, Integer status) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("订单不存在: " + id));
        order.setStatus(status);
        System.out.println("[DB更新] t_order 更新状态 id = " + id + ", status = " + status);
        return orderRepository.save(order);
    }

    /**
     * 删除订单：先把实体查出来，才能拿到 orderNo / userId 去清掉另外两个缓存
     */
    @Caching(evict = {
            @CacheEvict(value = CACHE_ORDER, key = "#result.id"),
            @CacheEvict(value = CACHE_ORDER_NO, key = "#result.orderNo"),
            @CacheEvict(value = CACHE_USER_ORDERS, key = "#result.userId")
    })
    public Order delete(Long id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("订单不存在: " + id));
        orderRepository.deleteById(id);
        System.out.println("[DB删除] t_order 删除 id = " + id);
        return order;
    }

    /**
     * 清空所有订单缓存（压测前重置现场用）
     */
    @Caching(evict = {
            @CacheEvict(value = CACHE_ORDER, allEntries = true),
            @CacheEvict(value = CACHE_ORDER_NO, allEntries = true),
            @CacheEvict(value = CACHE_USER_ORDERS, allEntries = true)
    })
    public void clearAllOrdersCache() {
        System.out.println("[缓存清除] 清空所有订单缓存");
    }

    private String generateOrderNo() {
        return "NO" + System.currentTimeMillis() + ThreadLocalRandom.current().nextInt(1000, 9999);
    }
}
