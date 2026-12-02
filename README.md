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

- **L1 = Caffeine**：最多 10000 条，基础 TTL 30 秒（叠加 ±20% 随机抖动），开启命中统计。
- **L2 = Redis**：默认 TTL 5 分钟，订单相关缓存错峰为 5 / 6 / 4 分钟，key 形如 `cacheName::key`。
- 读取顺序 L1 → L2，L2 命中后回填 L1；写入时 L1、L2 双写；删除时**先删 L2 再删 L1**，避免并发回填脏数据。
- 支持缓存空值：查询不存在的 ID 只落库一次，之后命中负数缓存（防穿透）。
- `getById` 使用 `@Cacheable(sync = true)`，热点 key 并发未命中时按 key 加锁，只回源一次（防击穿）。
- `CacheConfig` 为 Redis 序列化补了 `JavaTimeModule`，`LocalDateTime` 可按 ISO-8601 正常读写。

#### 订单缓存示例

`OrderService` 按三个维度分别建缓存，演示“同一份数据、多个缓存入口”的一致性处理：

| 缓存名 | Key | 说明 |
| --- | --- | --- |
| `order` | `id` | 按主键查询 |
| `order:no` | `orderNo` | 按订单号查询 |
| `order:user` | `userId` | 用户订单列表 |

一致性策略：

- 修改状态：三个维度（`order`、`order:no`、`order:user`）的缓存全部失效，再广播给其他实例清 L1。
- 新增订单：失效该用户列表缓存和该订单 ID 的负数缓存。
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

#### 缓存三大问题防护

| 问题 | 方案 | 位置 |
| --- | --- | --- |
| 穿透 | 缓存空值（`NullValue`），查不到的 ID 不再反复打数据库 | `MultiLevelCache` 允许空值 + `RedisCache` 的 `BINARY_NULL_VALUE` |
| 击穿 | 热点 key 回源时按 key 加锁，双检后只让一个线程查库；`getById` 使用 `@Cacheable(sync = true)` | `MultiLevelCache#get(key, Callable)` |
| 雪崩 | L1 逐条 TTL 加 ±20% 抖动；Redis 按缓存名错开 TTL（order 5 分钟、order:no 6 分钟、order:user 4 分钟） | `JitterExpiry` + `CacheConfig` |

> 说明：Spring Cache 抽象不支持 Redis 逐条随机 TTL，这里用「按缓存名错峰 + L1 抖动」表达雪崩防护思路。

#### 多实例 L1 一致性

- 一个实例执行 `@CacheEvict` / `@CacheEvict(allEntries)` 时，`MultiLevelCache` 在删除本地 L2、L1 后，会通过 Kafka 广播失效消息；其他实例收到后只清理自己的 L1，下次读取从共享的 L2/DB 拿最新数据。
- topic：`cache-invalidate`；每个实例使用唯一消费组（`cache-invalidate-group-${random.uuid}`）实现广播语义。
- 开关：`cache.invalidate.enabled`（默认 true）；Kafka 不可用时广播失败只告警，不影响业务，L1 最迟 30 秒自然过期。
- 正常回填（`put`）不广播，只有 `evict` / `clear` 才广播，避免回填造成广播风暴。

### 3. Kafka

- `KafkaProducerService` 提供同步/异步发送，`KafkaConsumerService` 通过 `@KafkaListener` 消费。
- 运行时连接 `localhost:9092`（见 `application-kafka.yaml`），topic 默认为 `test-topic`。
- 额外使用 `cache-invalidate` topic 做多实例缓存失效广播，见上文「多实例 L1 一致性」。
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
| `application-kafka.yaml` | Kafka 生产者/消费者 + 多实例缓存失效广播配置 |
| `src/test/resources/application-test.yaml` | 测试配置：MySQL `high_test`、Redis database 1、`ddl-auto: create`，默认关闭失效广播 |

JWT 参数：

```yaml
jwt:
  secret: HighProjectSecretKey2026ForJWTTokenGeneration
  access-expiration: 3600000      # 1 小时（毫秒）
  refresh-expiration: 604800000   # 7 天（毫秒）
```

缓存失效广播参数（`application-kafka.yaml`）：

```yaml
cache:
  invalidate:
    enabled: true
    topic: cache-invalidate
    group: cache-invalidate-group
```

> 配置里的数据库密码、Redis 密码、JWT 密钥均为本地演示用，部署到真实环境前请改为环境变量或密钥管理服务。

## 测试

| 测试类 | 覆盖内容 |
| --- | --- |
| `MultiLevelCacheTest` | `users` 缓存：L1 命中、Redis 写入、更新/删除/清空、并发查询、空值缓存 |
| `OrderCacheTest` | 订单缓存：L1/L2 命中与回填、空值防穿透、单飞回源、列表失效、三维度删除、L2 空值回读 |
| `CacheInvalidationTest` | Kafka 广播失效：其他实例的消息清掉本实例 L1、清空广播（嵌入式 Kafka） |
| `KafkaTest` | 单条、批量、带 key、异步、并发、1000 条吞吐（嵌入式 Kafka） |

前置条件：MySQL 与 Redis 已启动。`application-test.yaml` 会连接 `high_test` 库（不存在时自动创建），并执行 `ddl-auto: create`，**每次测试都会重建表**，请勿指向开发库。Kafka 相关测试使用 `@EmbeddedKafka`，不需要外部 broker。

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

**启动后每秒刷 Kafka 连接 WARN**
- 应用默认激活 `kafka` profile，但本机没有 broker 在 `localhost:9092` 监听。
- 启动 Kafka 即可；如果暂时不跑 Kafka，可在 `application-kafka.yaml` 设置 `spring.kafka.listener.auto-startup: false` 关闭消费者自动连接。

## 目录结构

```
src/main/java/com/high
├── cache        # MultiLevelCache / TTL 抖动 / 失效广播接口
├── common       # Result / ResultCode / GlobalExceptionHandler
├── config       # 缓存、JWT、Web、CORS、Knife4j、Kafka topic 配置
├── controller   # Auth / Order / Test
├── entity       # User / UserToken / Order
├── interceptor  # JwtInterceptor
├── kafka        # 生产者 / 消费者 / 缓存失效广播
├── repository   # JPA Repository
├── service      # Auth / Order / Test
└── util         # JwtUtil
```
