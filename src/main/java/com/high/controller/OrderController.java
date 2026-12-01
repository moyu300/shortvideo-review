package com.high.controller;

import com.high.common.Result;
import com.high.entity.Order;
import com.high.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 订单缓存测试接口
 * <p>
 * 路径挂在 /test/** 下，这样会被 WebConfig 里的 JWT 拦截器放行，
 * 压测缓存时不用先登录拿 token。等真要当业务接口用，再把路径挪到 /order 并加上鉴权。
 */
@Tag(name = "订单缓存测试接口")
@RestController
@RequestMapping("/test/order")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @Operation(summary = "按ID查询订单（L1 -> L2 -> DB）")
    @GetMapping("/{id}")
    public Result<Order> getById(@PathVariable Long id) {
        return Result.success("success", orderService.getById(id));
    }

    @Operation(summary = "按订单号查询订单")
    @GetMapping("/no/{orderNo}")
    public Result<Order> getByOrderNo(@PathVariable String orderNo) {
        return Result.success("success", orderService.getByOrderNo(orderNo));
    }

    @Operation(summary = "按用户ID查询订单列表")
    @GetMapping("/user/{userId}")
    public Result<List<Order>> listByUserId(@PathVariable Long userId) {
        return Result.success("success", orderService.listByUserId(userId));
    }

    @Operation(summary = "查询全部订单（不走缓存，用于对比）")
    @GetMapping("/all")
    public Result<List<Order>> listAll() {
        return Result.success("success", orderService.listAll());
    }

    @Operation(summary = "新增订单（失效该用户的列表缓存）")
    @PostMapping
    public Result<Order> create(@RequestBody Order order) {
        return Result.success("success", orderService.create(order));
    }

    @Operation(summary = "修改订单状态（覆盖单个缓存，失效关联缓存）")
    @PutMapping("/{id}/status/{status}")
    public Result<Order> updateStatus(@PathVariable Long id, @PathVariable Integer status) {
        return Result.success("success", orderService.updateStatus(id, status));
    }

    @Operation(summary = "删除订单（清空该订单的所有缓存入口）")
    @DeleteMapping("/{id}")
    public Result<Order> delete(@PathVariable Long id) {
        return Result.success("success", orderService.delete(id));
    }

    @Operation(summary = "清空所有订单缓存")
    @DeleteMapping("/cache")
    public Result<String> clearCache() {
        orderService.clearAllOrdersCache();
        return Result.success("success", "订单缓存已清空");
    }
}
