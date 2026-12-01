# High

一个 Spring Boot 3.2.6 / Java 17 的中间件实践项目，把 **JWT 双 Token 认证**、**Caffeine + Redis 多级缓存**、**Kafka 收发**串成一套可运行的示例，并附带 Knife4j 接口文档与单元测试。

## 技术栈

| 组件 | 用途 |
| --- | --- |
| Spring Boot 3.2.6 / Java 17 | 基础框架 |
| Spring Data JPA + MySQL | 持久化 |
| Spring Data Redis (Lettuce) | L2 分布式缓存 / Token 存储 |
| Caffeine | L1 本地缓存 |
| Spring Kafka | 消息收发 |
| jjwt 0.12.5 | JWT 生成与校验 |
| Knife4j 4.5.0 / SpringDoc | 接口文档 |

## 功能模块

### 1. JWT 双 Token 认证

- **Access Token**：有效期 1 小时，用于接口访问。
- **Refresh Token**：有效期 7 天，用于换取新的 Token。
- 登录后 Token 同时写入 `user_token` 表和 Redis，Redis key 为 `token:access:{userId}`、`token:refresh:{userId}`。
- `JwtInterceptor` 默认拦截 `/**`，校验 JWT 签名、过期时间，并要求 Redis 中的 token 与请求头一致；登出后立即失效。
- 免登录路径：`/auth/login`、`/auth/refresh`、`/test/**` 以及文档相关路径。

| 接口 | 说明 |
| --- | --- |
| `POST /auth/login` | 登录，返回 accessToken / refreshToken |
| `POST /auth/refresh` | 用 refreshToken 换取新 Token |
| `POST /auth/logout` | 登出，删除库和 Redis 中的 Token |

登录示例：

```bash
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"test","password":"123456"}'
```

### 2. 多级缓存

`com.high.cache.MultiLevelCache` 是手写实现，组合两层缓存：

- **L1 = Caffeine**：最多 10000 条，写入后 30 秒过期，开启命中统计。
- **L2 = Redis**：全局 TTL 5 分钟，key 形如 `cacheName::key`。
- 读取顺序 L1 → L2，L2 命中后回填 L1；写入时 L1、L2 双写；删除时**先删 L2 再删 L1**，避免并发回填脏数据。
- 不缓存 null 值（查询不存在的 ID 会持续落到数据库，可在 `MultiLevelCache` 构造参数中调整）。
- `CacheConfig` 为 Redis 序列化补了 `JavaTimeModule`，`LocalDateTime` 可按 ISO-8601 正常读写。

#### 订单缓存示例

`OrderService` 按三个维度分别建缓存，演示“同一份数据、多个缓存入口”的一致性处理：

| 缓存名 | Key | 说明 |
| --- | --- | --- |
| `order` | `id` | 按主键查询 |
| `order:no` | `orderNo` | 按订单号查询 |
| `order:user` | `userId` | 用户订单列表 |

一致性策略：

- 修改状态：`@CachePut` 覆盖 `order`，同时失效 `order:no`、`order:user`。
- 新增订单：失效该用户的列表缓存。
- 删除订单：三个维度的缓存一起清掉。

接口（挂在 `/test/**` 下，免登录，方便压测）：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/test/order/{id}` | 按 ID 查询（L1 → L2 → DB） |
| GET | `/test/order/no/{orderNo}` | 按订单号查询 |
| GET | `/test/order/user/{userId}` | 按用户查询列表 |
| GET | `/test/order/all` | 全量查询（不走缓存，用于对比） |
| POST | `/test/order` | 新增订单 |
| PUT | `/test/order/{id}/status/{status}` | 修改状态 |
| DELETE | `/test/order/{id}` | 删除订单 |
| DELETE | `/test/order/cache` | 清空所有订单缓存 |

`TestService` 里另有一套 `users` 缓存的演示（按用户 ID 查询/更新/删除），由 `MultiLevelCacheTest` 覆盖。

### 3. Kafka

- `KafkaProducerService` 提供同步/异步发送，`KafkaConsumerService` 通过 `@KafkaListener` 消费。
- 运行时连接 `localhost:9092`（见 `application-kafka.yaml`），topic 默认为 `test-topic`。
- 测试使用 `@EmbeddedKafka` 在内存中启动 broker，不依赖外部 Kafka。

### 4. 接口文档

启动后访问：

- Knife4j：<http://localhost:8080/doc.html>
- Swagger UI：<http://localhost:8080/swagger-ui.html>
- OpenAPI JSON：<http://localhost:8080/v3/api-docs>

文档分为「认证管理」「测试接口」「全部接口」三组。

## 快速开始

### 环境准备

1. **JDK 17 + Maven**
2. **MySQL 8**：创建数据库 `high`，默认账号 `root/root`（表结构由 JPA `ddl-auto: update` 自动维护）。
3. **Redis**：`localhost:6379`，密码 `123456`（应用使用 database 1）。
4. **Kafka**（可选，只有运行 Kafka 模块时需要）：`localhost:9092`。

初始化测试用户（可选）：

```bash
mysql -u root -p high < src/main/resources/db/test-data.sql
```

默认账号：`test / 123456`、`admin / admin123`。

### 启动

```bash
mvn spring-boot:run
```

或打包后运行：

```bash
mvn clean package -DskipTests
java -jar target/High-0.0.1-SNAPSHOT.jar
```

## 配置说明

| 文件 | 作用 |
| --- | --- |
| `application.yaml` | 主配置：JWT、Redis、MySQL、JPA，默认激活 `kafka` profile |
| `application-kafka.yaml` | Kafka 生产者/消费者配置 |
| `src/test/resources/application-test.yaml` | 测试配置：MySQL `high_test`、Redis database 1、`ddl-auto: create` |

JWT 参数：

```yaml
jwt:
  secret: HighProjectSecretKey2026ForJWTTokenGeneration
  access-expiration: 3600000      # 1 小时（毫秒）
  refresh-expiration: 604800000   # 7 天（毫秒）
```

> 配置里的数据库密码、Redis 密码、JWT 密钥均为本地演示用，部署到真实环境前请改为环境变量或密钥管理服务。

## 测试

| 测试类 | 覆盖内容 |
| --- | --- |
| `MultiLevelCacheTest` | `users` 缓存：L1 命中、Redis 写入、更新/删除/清空、并发查询、空值 |
| `OrderCacheTest` | 订单缓存：L1/L2 命中与回填、`@CachePut` 覆盖、列表失效、三维度删除、缓存穿透 |
| `KafkaTest` | 单条、批量、带 key、异步、并发、1000 条吞吐（嵌入式 Kafka） |

前置条件：MySQL 与 Redis 已启动。`application-test.yaml` 会连接 `high_test` 库（不存在时自动创建），并执行 `ddl-auto: create`，**每次测试都会重建表**，请勿指向开发库。

```bash
# 全部测试
mvn test

# 指定测试类
mvn test -Dtest=OrderCacheTest

# 指定方法
mvn test -Dtest=OrderCacheTest#testL1CacheHit
```

## 常见问题

**接口返回 401**
- 除 `/auth/login`、`/auth/refresh`、`/test/**` 和文档路径外都需要 token。
- 请求头格式：`Authorization: Bearer {accessToken}`。
- 确认 Redis 正常运行：拦截器会比对 Redis 中的 token。

**doc.html 打不开或空白**
- 先用 <http://localhost:8080/v3/api-docs> 确认能返回 JSON。
- 确认应用已重启、端口为 8080。
- 文档路径已在 `WebConfig` 中加入拦截器白名单。

**测试报主键冲突 / 数据残留**
- 测试使用 `ddl-auto: create` 重建表，且每个用例在 `@BeforeEach` 中清理数据与 Redis 缓存。
- 如果仍然冲突，确认测试连的是 `high_test` 而不是开发库。

**缓存没生效**
- 确认 `CacheConfig` 上的 `@EnableCaching` 存在（启动类上不再重复开启）。
- 观察控制台的 `[DB查询]` 日志：出现代表落到数据库，没出现代表命中缓存。

## 目录结构

```
src/main/java/com/high
├── cache        # MultiLevelCache / MultiLevelCacheManager
├── common       # Result / ResultCode / GlobalExceptionHandler
├── config       # 缓存、JWT、Web、CORS、Knife4j 配置
├── controller   # Auth / Order / Test
├── entity       # User / UserToken / Order
├── interceptor  # JwtInterceptor
├── kafka        # 生产者 / 消费者
├── repository   # JPA Repository
├── service      # Auth / Order / Test
└── util         # JwtUtil
```
