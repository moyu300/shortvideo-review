# 多级缓存测试说明

## 📋 测试概述

本测试类验证了 L1(Caffeine) + L2(Redis) 的多级缓存机制的正确性。

## 🧪 测试用例列表

### 1. **首次查询测试** (`testFirstQueryShouldHitDatabase`)
- **目的**: 验证首次查询会访问数据库
- **预期**: 控制台输出 "[数据库查询]" 日志

### 2. **L1缓存命中测试** (`testSecondQueryShouldHitL1Cache`)
- **目的**: 验证第二次查询命中L1缓存（Caffeine）
- **预期**: 不会再次访问数据库，速度更快

### 3. **Redis缓存验证** (`testL2CacheExistsInRedis`)
- **目的**: 验证数据同时存在于Redis中
- **预期**: Redis中存在对应的缓存key

### 4. **更新缓存测试** (`testUpdateUserShouldUpdateCache`)
- **目的**: 验证更新操作会同步更新缓存
- **预期**: 查询返回更新后的数据

### 5. **删除缓存测试** (`testDeleteUserShouldClearCache`)
- **目的**: 验证删除操作会清除缓存
- **预期**: Redis中的缓存被删除

### 6. **清除所有缓存测试** (`testClearAllCache`)
- **目的**: 验证批量清除缓存功能
- **预期**: 所有缓存被清空，下次查询访问数据库

### 7. **并发查询测试** (`testConcurrentQueries`)
- **目的**: 验证多线程并发查询的正确性
- **预期**: 10个线程同时查询都能成功获取数据

### 8. **空值查询测试** (`testQueryNonExistentUser`)
- **目的**: 验证查询不存在用户的处理
- **预期**: 返回null（根据配置可能不缓存null值）

## 🚀 运行测试

### 前置条件

1. **确保Redis正在运行**
   ```bash
   # Windows
   redis-server.exe
   
   # Linux/Mac
   redis-server
   ```

2. **确保MySQL正在运行**
   - 测试会自动创建 `high_test` 数据库
   - 使用独立的数据库避免污染开发数据

### 运行方式

#### 方式1：IDEA中运行
1. 打开 `MultiLevelCacheTest.java`
2. 右键点击类名或方法名
3. 选择 "Run 'MultiLevelCacheTest'"

#### 方式2：Maven命令运行
```bash
# 运行所有测试
mvn test

# 运行特定测试类
mvn test -Dtest=MultiLevelCacheTest

# 运行特定测试方法
mvn test -Dtest=MultiLevelCacheTest#testFirstQueryShouldHitDatabase
```

#### 方式3：Gradle命令运行（如果使用Gradle）
```bash
gradle test --tests MultiLevelCacheTest
```

## 📊 查看测试结果

### 控制台输出示例

```
创建测试用户，ID: 1
=== 缓存已清除 ===

【测试1】首次查询用户
[数据库查询] 正在从数据库查询用户ID: 1
✓ 首次查询成功，数据来自数据库

【测试2】测试L1缓存命中
[数据库查询] 正在从数据库查询用户ID: 1
✓ 第一次查询完成（数据库）
✓ 第二次查询成功（应命中L1缓存）

清理测试用户完成
```

### 关键观察点

1. **数据库访问日志**: 
   - `[数据库查询]` - 表示访问了数据库
   - 如果没有这个日志，说明命中了缓存

2. **缓存操作日志**:
   - `[缓存清除]` - 表示清除了缓存
   - `[数据库更新]` - 表示更新了数据库

3. **Redis中的数据**:
   - 可以使用 Redis CLI 查看: `redis-cli -n 1 KEYS "users::*"`

## 🔍 调试技巧

### 1. 启用详细日志

在 `application-test.yaml` 中已经配置了DEBUG级别日志：
```yaml
logging:
  level:
    com.high: DEBUG
    org.springframework.cache: DEBUG
```

### 2. 手动检查Redis

```bash
# 连接到测试数据库
redis-cli -n 1

# 查看所有users缓存
KEYS users::*

# 查看具体key的值
GET users::1

# 查看TTL
TTL users::1
```

### 3. 查看Caffeine统计信息

可以在代码中添加：
```java
// 获取Caffeine缓存统计
CacheManager caffeineManager = ...;
Cache cache = caffeineManager.getCache("users");
// 查看命中率等统计信息
```

## ⚠️ 注意事项

1. **测试隔离性**: 
   - 每个测试方法执行前都会清除缓存
   - 使用独立的测试数据库（database: 1）

2. **数据清理**:
   - `@AfterAll` 会自动清理测试数据
   - JPA配置为 `create-drop`，测试结束后自动删除表

3. **并发测试**:
   - 并发测试可能受机器性能影响
   - 如果失败可以尝试减少线程数

4. **Redis连接**:
   - 确保Redis密码和端口配置正确
   - 测试使用database 1，避免影响开发数据

## 🐛 常见问题

### Q1: 测试失败，提示无法连接Redis
**解决**: 
- 检查Redis是否启动
- 确认 `application-test.yaml` 中的Redis配置

### Q2: 数据库连接失败
**解决**:
- 检查MySQL是否启动
- 确认用户名密码正确
- 测试会自动创建 `high_test` 数据库

### Q3: 缓存没有生效
**解决**:
- 检查 `@EnableCaching` 是否配置
- 确认方法上的 `@Cacheable` 注解
- 查看日志中是否有缓存相关错误

### Q4: 并发测试不稳定
**解决**:
- 增加线程等待时间
- 减少并发线程数
- 检查是否有竞态条件

## 📝 扩展测试

你可以添加更多测试场景：

1. **缓存穿透测试**: 大量查询不存在的key
2. **缓存雪崩测试**: 大量key同时过期
3. **缓存击穿测试**: 热点key过期时的并发查询
4. **TTL过期测试**: 验证缓存自动过期
5. **分布式环境测试**: 多实例间的缓存一致性

## 🎯 性能基准

根据测试结果，你可以得到：

- **L1缓存命中率**: 应该在90%以上（对于重复查询）
- **L2缓存命中率**: 取决于业务场景
- **平均响应时间**: 
  - L1命中: < 1ms
  - L2命中: 5-10ms
  - 数据库查询: 50-100ms

这些数据可以帮助你优化缓存配置！
