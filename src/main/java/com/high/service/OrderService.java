package com.high.service;

import com.high.entity.Order;
import com.high.repository.OrderRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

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

    public OrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    /**
     * 按ID查询：第一次走数据库，之后 L1(Caffeine) -> L2(Redis)
     */
    @Cacheable(value = CACHE_ORDER, key = "#id")
    public Order getById(Long id) {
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
     * 新增订单：该用户的列表缓存直接失效
     */
    @CacheEvict(value = CACHE_USER_ORDERS, key = "#result.userId")
    public Order create(Order order) {
        if (order.getOrderNo() == null || order.getOrderNo().isBlank()) {
            order.setOrderNo(generateOrderNo());
        }
        System.out.println("[DB写入] 新增订单 userId = " + order.getUserId());
        return orderRepository.save(order);
    }

    /**
     * 修改订单状态：
     * order 缓存用 @CachePut 直接覆盖（返回的是最新数据，不需要白跑一次查询）
     * order:no、order:user 这两个缓存没法局部更新，只能失效
     */
    @Caching(
            put = @CachePut(value = CACHE_ORDER, key = "#result.id"),
            evict = {
                    @CacheEvict(value = CACHE_ORDER_NO, key = "#result.orderNo"),
                    @CacheEvict(value = CACHE_USER_ORDERS, key = "#result.userId")
            }
    )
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
