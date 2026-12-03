# High 短视频审核后台

面向运营人员的短视频内容审核与数据管理后台，包含视频管理、多级分类、内容审核、数据统计，基于对象存储与消息队列支撑短视频的**高吞吐**流转。运营后台本身不是高并发场景，项目关注的是上传可靠性、异步处理吞吐与读接口缓存效率。

## 功能

| 模块 | 能力 |
| --- | --- |
| 视频管理 | MinIO 分片上传、断点续传、合并/中止、分页与详情 |
| 分类管理 | 多级分类 CRUD、树形查询、Redis 缓存与变更失效 |
| 标签管理 | 内容标签与风险标签 CRUD、分组展示、视频打标、驳回风险标签快照 |
| 内容审核 | RabbitMQ 异步转码，默认进入待复审；人工通过/驳回、下架与重新上架 |
| 数据统计 | Redis 计数器、概览/分类/趋势查询、定时落库与 DB 回退 |
| 认证 | JWT 双 Token 登录、刷新、登出 |
| 运营控制台 | Vue 3 登录、视频上传、分类树、审核抽屉、统计仪表盘 |
| 文档 | Knife4j / Swagger，支持 Bearer Token 调试 |

## 技术栈

- Spring Boot 3.2.6 / Java 17
- MySQL 8 + MyBatis-Plus
- Redis（分类树缓存、统计计数器、Token）
- MinIO（S3 兼容协议，multipart 分片上传）
- RabbitMQ（转码/审核异步任务、重试、死信）
- JWT（jjwt）、Knife4j
- 前端：Vue 3 + Vite + Axios（定制主题，不依赖组件库）

> 说明：MinIO 官方 Java SDK 没有公开的手动分片 API，项目使用 AWS SDK v1 的 S3 客户端连接 MinIO，存储仍然是本地 MinIO。

## 架构

```mermaid
flowchart LR
    Vue[Vue 3 控制台] --> API[Spring Boot API]
    API --> MySQL[(MySQL)]
    API --> Redis[(Redis)]
    API --> MinIO[(MinIO)]
    API -- video.transcode --> MQ[RabbitMQ]
    MQ --> Transcode[转码 Worker]
    Transcode -- video.review --> MQ
    MQ --> Review[审核 Worker]
    Transcode --> MySQL
    Review --> MySQL
    Review --> Redis
```

## 界面预览

| 登录 | 数据概览 |
| --- | --- |
| ![登录](docs/screenshots/login.png) | ![数据概览](docs/screenshots/dashboard.png) |

| 视频管理 | 分片上传 |
| --- | --- |
| ![视频管理](docs/screenshots/videos.png) | ![分片上传](docs/screenshots/upload.png) |

| 人工复审（风险标签） | 运营下架/重新上架 |
| --- | --- |
| ![人工复审](docs/screenshots/review-tags.png) | ![运营下架](docs/screenshots/review-published.png) |

| 分类管理 | 标签管理 |
| --- | --- |
| ![分类管理](docs/screenshots/categories.png) | ![标签管理](docs/screenshots/tags.png) |

## 分层结构

项目采用“按业务模块分包、模块内分层”的组织方式：

| 层 | 职责 | 示例 |
| --- | --- | --- |
| controller | HTTP 入参出参、鉴权与参数校验 | `VideoUploadController` |
| service | 业务编排、事务、消息投递 | `VideoUploadService`、`VideoPipelineService` |
| mapper | MyBatis-Plus 数据访问 | `VideoMapper` |
| entity / dto | 存储模型 / 接口模型 | `Video`、`InitUploadRequest` |
| config / common | 中间件配置、统一返回与异常 | `RabbitMqConfig`、`Result` |

业务模块：`auth`、`video`、`category`、`tag`、`review`、`stats`。controller 只依赖 service，service 负责编排和 mapper 访问。

## 核心设计

### 分片上传与断点续传

- 上传接口：`init` 创建视频和 multipart 会话，`part` 上传分片，`GET` 查询已传分片，`complete` 合并，`DELETE` 中止。
- 默认分片 8MB，单文件上限 10GB；除最后一片外，每个分片至少 5MB。
- 分片 ETag 与数量记录在 `video_upload_session.uploaded_parts`，并发分片用数据库行锁合并。
- objectKey 格式：`videos/{yyyyMMdd}/{uuid}/{文件名}`。
- 上传完成后视频状态变为 `UPLOADED`，并投递转码任务。

### 异步审核流水线

```text
上传完成 → TRANSCODE → REVIEWING
        → PENDING_REVIEW（默认人工复审）
        → 运营通过 / 驳回 → PUBLISHED / REJECTED
        → 已发布可下架 → TAKEN_DOWN → 重新上架
```

- 任务状态记录在 `review_task`，包含类型、状态、重试次数和错误信息。
- Spring Retry 重试 3 次，耗尽后消息进入 `video.dlq`，任务标记 `FAILED`。
- 默认 `video.review.mode=manual`：转码完成后进入待复审，由运营在控制台或接口人工通过/驳回，并写入 `review_record`。
- 设置 `video.review.mode=auto` 时按标题规则自动审核（标题包含 `reject` 或“违规”则驳回）。
- 已发布视频可以下架为 `TAKEN_DOWN`，也可以重新上架；下架/上架会写入人工操作记录。
- 当前转码为模拟实现，后续可替换为真实 ffmpeg；审核可替换为真实 AI 服务。

### 标签体系

- `tag` 表用 `type` 区分内容标签（CONTENT）和风险标签（RISK），用 `group_code` 分组，风险标签另有 `BLOCK / HIGH / MEDIUM / LOW` 等级。
- 上传时可给视频选择内容标签；视频列表与审核抽屉会展示已打标签。
- 驳回时必须至少选择一个风险标签，标签名会快照到 `review_record.risk_tags` 并自动组成驳回原因，避免标签改名后篡改历史记录。
- 标签管理页支持按内容/风险两个视图分组维护，标签删除时会同步清理 `video_tag` 关联。

### 分类树缓存

- 树查询优先读 Redis `category:tree`，TTL 30 分钟；未命中查库组树并回填。
- 分类新增/修改/删除后删除缓存，下次查询自动重建。
- 删除分类前校验子分类和关联视频，避免产生孤立数据。

### 数据统计

- 上传、审核通过、审核驳回事件写入 Redis Hash：`stat:{yyyyMMdd}`，字段 `{categoryId}:{metric}`，同时维护总计行 `categoryId=0`。
- 概览/分类查询优先读 Redis；未命中回退 `stat_daily`。
- 定时任务和 `POST /admin/stats/flush` 手动接口把计数落库，使用唯一键 `(stat_date, category_id)` 做幂等 upsert。
- 趋势查询读取 `stat_daily`。

## 快速开始

### 环境准备

1. JDK 17 + Maven
2. MySQL 8：数据库 `high`，账号 `root/root`
3. Redis：`localhost:6379`，密码 `123456`，使用 database 1
4. RabbitMQ：`localhost:5672`，账号 `admin/123456`
5. MinIO：`localhost:9000`，账号 `minioadmin/minioadmin`
6. Node.js 18+：运行 Vue 控制台（只调后端接口时可不装）

如果本机已有 MySQL/Redis，可只启动新增服务：

```bash
docker compose up -d minio rabbitmq
```

MinIO 社区版已归档，`docker-compose.yml` 中固定了一个可拉取的归档镜像；如果你的网络能访问其他镜像源，可以替换 `image:`。

### 建表与测试账号

```bash
# 如果 MySQL 在 Docker 中
docker exec -i mysql mysql -uroot -proot high < src/main/resources/db/shortvideo-schema.sql
docker exec -i mysql mysql -uroot -proot high < src/main/resources/db/shortvideo-seed.sql

# 或者本机有 mysql 客户端
mysql -u root -p high < src/main/resources/db/shortvideo-schema.sql
mysql -u root -p high < src/main/resources/db/shortvideo-seed.sql
```

种子数据包含 `smoke/123456`、`admin/admin123` 账号，7 个一级分类及 14 个子分类（影视、音乐、生活、运动、游戏、知识、萌宠），以及 22 个内容标签和 25 个风险标签。

如果数据库是新增标签功能前创建的，执行一次增量脚本：

```bash
docker exec -i mysql mysql -uroot -proot high < src/main/resources/db/shortvideo-tag-migration.sql
docker exec -i mysql mysql -uroot -proot high < src/main/resources/db/shortvideo-seed.sql
```

如果是从更早版本升级，旧表清理脚本在 `src/main/resources/db/cleanup-legacy.sql`，确认不再需要旧订单/序列数据后手动执行。

### 启动

```bash
mvn spring-boot:run
```

- Knife4j：<http://localhost:8080/doc.html>
- 先调用 `/auth/login`（`smoke/123456`）获取 `accessToken`，点击页面上的 Authorize 填写 Bearer Token。
- 「运营后台」分组包含视频、分类、标签、审核、统计接口。

### 启动前端

```bash
cd frontend
npm install
npm run dev
```

访问 <http://localhost:5173>，使用 `smoke / 123456` 登录。开发环境下 Vite 会把 `/auth` 和 `/admin` 代理到 `http://localhost:8080`。

生产构建：

```bash
npm run build
npm run preview
```

前后端不同域名时，用 `VITE_API_BASE` 指定后端地址，或把 `frontend/dist` 交给 Nginx 托管并反代 `/auth`、`/admin`。

### 冒烟脚本

```bash
BASE_URL=http://localhost:8080 CATEGORY_ID=100 scripts/upload-smoke.sh
```

脚本会登录、初始化分片、上传、合并，并轮询视频最终状态和审核记录。

## API 概览

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/auth/login` | 登录 |
| POST | `/auth/refresh` | 刷新 Token |
| POST | `/auth/logout` | 登出 |
| POST | `/admin/video/upload/init` | 初始化分片上传 |
| PUT | `/admin/video/upload/{uploadId}/part` | 上传分片 |
| GET | `/admin/video/upload/{uploadId}` | 查询已传分片（续传） |
| POST | `/admin/video/upload/{uploadId}/complete` | 合并分片 |
| DELETE | `/admin/video/upload/{uploadId}` | 中止上传 |
| GET | `/admin/video/page` | 视频分页 |
| GET | `/admin/video/{id}` | 视频详情 |
| POST | `/admin/video/{id}/takedown` | 下架视频 |
| POST | `/admin/video/{id}/republish` | 重新上架 |
| GET | `/admin/category/tree` | 分类树（Redis） |
| GET | `/admin/category/list` | 平铺分类 |
| POST | `/admin/category` | 新增分类 |
| PUT | `/admin/category/{id}` | 修改分类 |
| DELETE | `/admin/category/{id}` | 删除分类 |
| GET | `/admin/tag/list` | 标签列表（可按 type/status 过滤） |
| POST | `/admin/tag` | 新增标签 |
| PUT | `/admin/tag/{id}` | 修改标签 |
| DELETE | `/admin/tag/{id}` | 删除标签 |
| GET | `/admin/tag/video/{videoId}` | 查询视频标签 |
| PUT | `/admin/tag/video/{videoId}` | 覆盖视频内容标签 |
| GET | `/admin/review/tasks/{videoId}` | 任务状态 |
| GET | `/admin/review/records/{videoId}` | 审核记录 |
| POST | `/admin/review/requeue/{videoId}` | 重投未成功任务 |
| POST | `/admin/review/{videoId}/manual` | 人工复审（驳回归属风险标签） |
| GET | `/admin/stats/overview` | 统计概览 |
| GET | `/admin/stats/category` | 分类统计 |
| GET | `/admin/stats/trend` | 按日趋势 |
| POST | `/admin/stats/flush` | 手动落库 |

## 配置

关键配置在 `src/main/resources/application.yaml`：

- `spring.datasource`：MySQL
- `spring.data.redis`：Redis database 1
- `spring.rabbitmq`：RabbitMQ 连接与监听重试（3 次，拒绝后进死信）
- `spring.servlet.multipart`：分片上传大小限制
- `minio.*`：MinIO 地址、bucket、分片大小、文件上限
- `video.pipeline.max-attempts`：流水线最大重试次数
- `video.stats.flush-enabled / flush-interval-ms`：统计落库开关与间隔
- `jwt.*`：JWT 密钥与过期时间

> 数据库密码、Redis 密码、JWT 密钥均为本地演示值，真实环境请改为环境变量或密钥管理。

## 测试

```bash
mvn clean test
```

当前 **37 个测试全部通过**：

| 测试类 | 覆盖内容 |
| --- | --- |
| `VideoUploadServiceTest` | 初始化、超限、分片、缺片、合并、中止 |
| `VideoPipelineServiceTest` | 转码/审核状态流转、人工复审等待、幂等、重试上限 |
| `VideoLifecycleServiceTest` | 人工通过/驳回、风险标签必填、下架、重新上架、状态校验 |
| `TagServiceTest` | 标签创建校验、风险等级、类型校验、删除清理关联 |
| `CategoryServiceTest` | 树缓存命中/未命中、变更失效、删除与循环校验 |
| `StatsServiceTest` | Redis 计数、概览/分类、DB 回退、落库 |

以上都是不依赖外部中间件的单元测试，`mvn clean test` 不需要启动 MySQL/Redis/RabbitMQ/MinIO。

前端构建验证：`cd frontend && npm run build`。

## 性能与压测

> 指标口径：内容审核后台的运营侧接口并发很低，主要指标是**上传可靠性**和**异步流水线吞吐/时延**。“高并发”只适用于分片上传的并发分片和读接口的缓存优化，不要写成“审核高并发”。

### 读接口

安装 k6 后：

```bash
k6 run -e BASE_URL=http://localhost:8080 -e VUS=50 -e DURATION=30s scripts/benchmark.js
```

脚本压测分类树、统计概览和视频分页，分别对应 Redis 缓存、Redis 预计算和数据库查询三条路径；它只覆盖后台读接口，不衡量审核流水线。

### 审核流水线

建议在固定模拟转码耗时下记录：

- 吞吐：每分钟完成转码/审核的视频数。
- 时延：`complete` 到 `PENDING_REVIEW` 的 P50/P95。
- 可靠性：任务成功率、重试次数分布、死信率。
- 扩展性：增加消费者实例后吞吐的变化。

本机单实例单次验证参考值（不是正式压测结论）：

- 分类树首次未命中约 45ms，命中缓存约 8.7ms
- 统计概览（Redis）约 11ms，分类统计约 7.9ms
- Redis key 删除后回退数据库约 25ms
- 单个 10MB 文件分两片上传成功，审核流水线约 1–2 秒完成（单任务时延，不是吞吐）

简历措辞建议（有实测再写数字）：

- “基于 MinIO multipart 实现分片上传与断点续传，支持 10GB 级文件，分片失败可重试。”
- “通过 RabbitMQ 异步解耦转码与审核，任务状态可追踪、消费幂等，端到端 P95 实测 XX 秒。”
- “Redis 缓存分类树与报表预计算，后台读接口 P95 从 XX ms 降至 XX ms。”
- “多消费者横向扩展，审核吞吐从 XX 条/分钟提升到 XX 条/分钟。”

不建议写“审核 1000+ QPS”“99%+ 成功率”这类没有口径的数字；如未实测，应写成设计目标并注明测试环境与方法。

## 目录结构

```text
src/main/java/com/high
├── auth          # 认证模块：controller/service/entity/mapper/util/interceptor/config
├── category      # 分类与 Redis 树缓存
├── common        # Result / 异常 / 统一返回
├── config        # 全局配置：MyBatis-Plus、MinIO、RabbitMQ、Knife4j、调度
├── tag           # 内容标签与风险标签
├── review        # 转码/审核流水线
├── stats         # 统计计数与落库
└── video         # 视频分片上传

frontend/                 # Vue 3 + Vite 控制台
├── src/api/              # 认证、视频、分类、标签、审核、统计 API
├── src/components/       # AppShell、上传弹窗、审核抽屉、Toast、Icon
├── src/views/            # 登录、概览、视频、分类、标签
├── src/stores/           # 认证状态
├── src/styles/           # 主题与布局
└── src/utils/            # 格式化、断点上传本地状态、标签分组

scripts/                  # upload-smoke.sh / benchmark.js
src/main/resources/db/    # schema / seed / cleanup
docs/screenshots/         # README 界面预览
```

## 已知限制与待办

- 转码为模拟实现；审核默认人工复审，`video.review.mode=auto` 时为标题规则审核。可替换为真实 ffmpeg / AI 服务。
- MinIO 社区版已归档，镜像锁定在归档版本；生产环境需评估替代方案或商业授权。
- 前端为演示级控制台，未做细粒度权限、国际化；生产建议用 Nginx 托管 `frontend/dist`。
- 旧库可能残留 `t_order`、`user_seq`、`user_token_seq`，确认无用后可执行 `src/main/resources/db/cleanup-legacy.sql`。
- 测试数据（`smoke` 用户、测试视频、分类、统计）可按需清理。

迁移过程与阶段计划见 [MIGRATION_PLAN.md](MIGRATION_PLAN.md)。
