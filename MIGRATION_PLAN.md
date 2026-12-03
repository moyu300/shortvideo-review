# 短视频审核后台迁移方案

## 1. 背景与目标

当前仓库是「JWT + 多级缓存 + Kafka」的中间件实践项目，订单模块只是缓存演示。目标是把主线业务切换为：

> 面向运营人员的短视频内容审核与数据管理后台，包含视频管理、多级分类、内容审核、数据统计，基于对象存储与消息队列支撑短视频的高吞吐流转。指标重点是大文件上传可靠性、异步处理吞吐与读接口缓存效率，而不是运营接口的高并发。

技术栈对齐为：Spring Boot、MySQL、MyBatis-Plus、Redis、MinIO、RabbitMQ。

迁移策略是**保留骨架、替换主线**，不是给订单模块改名。现有缓存与消息经验会复用到分类树缓存、报表预计算和异步审核链路上。

## 2. 现状与目标差距

| 维度 | 现状 | 目标 |
| --- | --- | --- |
| 业务 | 订单缓存演示 | 视频、分类、审核、统计 |
| 持久层 | JPA / Hibernate | MyBatis-Plus |
| 消息队列 | Kafka | RabbitMQ |
| 对象存储 | 无 | MinIO（分片上传、断点续传） |
| 缓存 | Caffeine + Redis 多级缓存 | Redis 分类树缓存、报表预计算 |
| 认证 | JWT 双 Token | 保留，作为运营后台登录 |
| 文档 | Knife4j | 保留 |

## 3. 资产处理

| 内容 | 处理 |
| --- | --- |
| Spring Boot 骨架、`Result`、全局异常、Knife4j、JWT | 保留 |
| Redis 接入、缓存配置、测试分层 | 保留并复用 |
| 订单模块、多级缓存、缓存三防 | 归档，不再作为主线（当前已在 `master` 留档） |
| Kafka 与 `cache-invalidate` | 迁移到 RabbitMQ，或在新链路稳定后移除 |
| JPA / Hibernate | 迁移到 MyBatis-Plus，迁移完成后移除 |
| `user` / `user_token` | 保留给 JWT，后续可重命名为 `app_user` |

仓库策略：从 `master` 切出 `feature/shortvideo` 分支执行迁移，确认稳定后再合并。

## 4. 目标架构

```
运营后台 API（Knife4j）
├── auth          登录 / 刷新 / 登出（JWT）
├── video         初始化分片上传 / 上传分片 / 续传查询 / 合并 / 中止 / 列表 / 详情
├── category      分类 CRUD / 树形查询（Redis 缓存）
├── tag           内容标签 / 风险标签 / 视频打标
├── review        审核提交 / 状态查询 / 审核记录 / 人工复审
└── stats         概览 / 分类分布 / 按日趋势（Redis 预计算）

基础设施
├── MySQL         视频、分类、标签、审核任务、审核记录、统计
├── Redis         分类树、统计计数器、分布式去重
├── MinIO         视频对象存储，multipart 分片上传
└── RabbitMQ      转码 / 审核异步任务、重试、死信
```

## 5. 数据模型

### video

| 字段 | 说明 |
| --- | --- |
| id | 主键 |
| title / description | 标题、描述 |
| category_id | 分类 |
| bucket / object_key | MinIO 位置 |
| file_name / content_type | 原始文件信息 |
| size_bytes | 文件大小 |
| duration_sec | 时长（转码后回填） |
| status | UPLOADING / UPLOADED / TRANSCODING / REVIEWING / PENDING_REVIEW / PUBLISHED / REJECTED / TAKEN_DOWN / FAILED |
| uploader_id | 上传运营账号 |
| create_time / update_time | 时间 |

### video_upload_session

| 字段 | 说明 |
| --- | --- |
| id | 主键 |
| upload_id | MinIO multipart uploadId |
| video_id | 关联视频 |
| file_name / size_bytes | 文件信息 |
| chunk_size / total_parts | 分片大小、分片数 |
| uploaded_parts | 已上传分片及 ETag（JSON，MEDIUMTEXT，支持万片级） |
| status | UPLOADING / COMPLETED / ABORTED / EXPIRED |
| expire_time | 会话过期时间 |

### category

`id`、`parent_id`、`name`、`level`、`sort`、`status`、`create_time`、`update_time`。邻接表模型，树形结果缓存到 Redis。

### review_task

`id`、`video_id`、`task_type`（TRANSCODE / REVIEW）、`status`、`attempts`、`error_msg`、`create_time`、`update_time`。用于异步任务状态追踪和重试。

### tag

`id`、`type`（CONTENT / RISK）、`group_code`、`name`、`severity`（BLOCK / HIGH / MEDIUM / LOW，仅风险标签）、`status`、`sort`、`create_time`、`update_time`。

### video_tag

`id`、`video_id`、`tag_id`、`create_time`。视频与标签的多对多关联，内容标签在上传时选择，风险标签在驳回时写入。

### review_record

`id`、`video_id`、`review_type`（AUTO / MANUAL）、`result`（PASS / REJECT）、`reason`、`risk_tags`（驳回风险标签快照）、`reviewer_id`、`create_time`。

### review_finding

`id`、`video_id`、`record_id`、`tag_id`、`label`、`start_sec`、`end_sec`、`confidence`、`provider`、`create_time`。记录机器审核命中的风险片段，审核页可点击定位播放时间。

### stat_daily

`id`、`stat_date`、`category_id`、`upload_count`、`pass_count`、`reject_count`、`create_time`。Redis 计数器定期落库。

## 6. 核心链路

### 6.1 分片上传与断点续传

接口：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/admin/video/upload/init` | 创建 video 和上传会话，返回 uploadId、分片大小、分片数 |
| PUT | `/admin/video/upload/{uploadId}/part` | 上传单个分片（partNumber + 文件流），记录 ETag |
| GET | `/admin/video/upload/{uploadId}` | 查询已上传分片，供续传跳过 |
| POST | `/admin/video/upload/{uploadId}/complete` | 合并分片，更新状态并投递审核任务 |
| DELETE | `/admin/video/upload/{uploadId}` | 中止上传，清理 MinIO multipart |

关键点：

- MinIO 兼容 S3 协议。MinIO 官方 Java SDK 没有公开的手动分片 API，因此 Java 端使用 AWS SDK v1 的 S3 客户端调用 `initiateMultipartUpload` / `uploadPart` / `listParts` / `completeMultipartUpload` / `abortMultipartUpload`，存储仍然是本地 MinIO。
- bucket 由应用首次上传时自动创建，本地不需要额外的初始化容器。
- objectKey 格式 `videos/{yyyyMMdd}/{uuid}/{fileName}`。
- 默认分片 16MB；4GB 约 256 片，10GB 约 640 片，低于 MinIO 的 10000 分片上限。
- 前端最多 3 个分片并发上传，单分片失败重试 3 次，上传请求超时 5 分钟；Spring multipart 阈值 20MB，避免分片先落临时磁盘。
- 断点续传以 `video_upload_session.uploaded_parts` 为准；该字段使用 `MEDIUMTEXT`，可容纳万片级 ETag 列表，并发写入用数据库行锁合并。
- 分片失败只重试该分片；当前尚未实现过期会话的定时清理任务。

### 6.2 审核流水线

```
上传完成
  → RabbitMQ: video.transcode
  → 转码 Worker（demo 可模拟）→ 更新状态 TRANSCODING
  → RabbitMQ: video.review
  → 审核 Worker → 机器初审（规则模拟）→ 写 review_record(AUTO) + review_finding
  → PENDING_REVIEW（默认人工复审）
  → 运营通过 / 驳回 → PUBLISHED / REJECTED
  → 驳回必须选择风险标签，名称快照到 review_record.risk_tags
  → 已发布可下架 → TAKEN_DOWN → 重新上架
失败 → 重试队列（TTL）→ 超过次数 → 死信队列
```

```mermaid
sequenceDiagram
    participant U as 上传接口
    participant DB as MySQL
    participant MQ as RabbitMQ
    participant T as 转码 Worker
    participant R as 审核 Worker
    participant O as 运营

    U->>DB: complete：video=UPLOADED, session=COMPLETED
    U->>DB: 创建 review_task(TRANSCODE)
    U->>MQ: 发送 video.transcode
    MQ->>T: 投递
    T->>DB: task=RUNNING, video=TRANSCODING
    T->>T: 模拟转码
    T->>DB: video=REVIEWING, 创建 review_task(REVIEW)
    T->>MQ: 发送 video.review
    T->>DB: transcode task=SUCCESS
    MQ->>R: 投递
    R->>DB: task=RUNNING, video=REVIEWING
    R->>R: 机器初审（规则模拟）
    R->>DB: 写 AUTO review_record + review_finding
    R->>DB: video=PENDING_REVIEW
    R->>DB: review task=SUCCESS
    O->>DB: 人工复审 PASS/REJECT
    O->>DB: 写 review_record, video=PUBLISHED/REJECTED
    O->>DB: 已发布可下架 -> TAKEN_DOWN -> 重新上架
    Note over T,R: 任一步失败：Spring Retry 重试 3 次；超过次数进入 video.dlq，任务置 FAILED
```

- Exchange：`video.exchange`（topic）；路由键 `video.transcode`、`video.review`。
- 队列：`video.transcode.queue`、`video.review.queue`，统一绑定死信交换机 `video.dlx`。
- 消费幂等：以 `review_task` 状态和版本号判断，重复消息直接跳过。
- 状态追踪：每次状态变化更新 `review_task`，接口可查询任务进度。
- 默认 `video.review.mode=manual`：机器初审结束后进入 `PENDING_REVIEW`，由运营人工通过/驳回；`auto` 模式下机器结论直接生效。
- 机器审核通过 `MachineReviewer` 接口实现，默认按标题关键词规则生成结论、风险标签和违规时间段，命中项写入 `review_finding`；后续可替换真实 AI / 云审核。
- 审核页播放与命中项定位见 6.5。
- 已发布视频支持下架/重新上架，操作写入人工审核记录；审核策略可插拔，demo 避免外部 AI 依赖。

### 6.3 分类树缓存

- 树形查询：`GET /admin/category/tree`，优先读 Redis `category:tree`。
- 分类新增/修改/删除后删除缓存，下次查询重建。
- 多实例场景可用 RabbitMQ fanout 广播失效，复用现有的 L1 一致性思路。
- 缓存 TTL 建议 30 分钟，避免长期脏数据。

### 6.4 数据统计预计算

- 上传、审核通过、审核驳回时，对 Redis Hash `stat:{yyyyMMdd}` 的 `{categoryId}:{metric}` 字段执行 `HINCRBY`。
- 定时任务（默认每分钟，可配置）把当日计数落库到 `stat_daily`，并生成报表缓存。
- 查询接口优先读 Redis，未命中再查 `stat_daily` 并回填。
- 报表接口只查预计算数据，避免实时聚合大表。

### 6.5 审核播放

- `GET /admin/video/{id}/playback` 为私有 MinIO 对象生成预签名 GET URL，默认 30 分钟，可通过 `minio.playback-url-minutes` 调整。
- `<video>` 直接访问 MinIO，依靠 HTTP Range 边下边播，拖动只请求目标片段，不经过 Spring Boot。
- 前端在到期前自动续签（剩余时间 10%，最多提前 2 分钟），换源后恢复 `currentTime` 和暂停/播放状态；播放错误时再刷新一次 URL。
- 浏览器必须能访问 `minio.endpoint`；跨网络部署需配置外网地址或反向代理。
- 当前直接播放原始文件，未做真实转码；浏览器不支持的编码/封装无法预览。

## 7. 分阶段计划

| 阶段 | 内容 | 验收标准 |
| --- | --- | --- |
| Phase 0 | 提交现有改动、切 `feature/shortvideo` 分支 | 工作区干净，分支就绪 |
| Phase 1 | 接入 MyBatis-Plus / MinIO / RabbitMQ，docker-compose，建表 | 四个中间件连通，应用可启动，测试通过 |
| Phase 2 | 分片上传、断点续传、合并、中止、视频列表/详情 | 中断后可续传，10GB 级文件可完成（按实测） |
| Phase 3 | RabbitMQ 转码/审核流水线、状态追踪、重试、死信 | 任务可追踪，失败可重试并进入死信 |
| Phase 4 | 分类 CRUD + Redis 树缓存 + 变更失效 | 树查询命中 Redis，变更后立即失效 |
| Phase 5 | 统计事件 + Redis 预计算 + 报表接口 | 报表查询不扫全表，预计算可落库 |
| Phase 6 | JMeter/k6 压测，记录指标，更新 README 与简历 | 指标可复现、口径可解释 |
| Phase 10 | 标签管理：内容/风险标签 CRUD、视频打标、驳回风险标签快照 | 标签可维护，驳回原因可追溯到风险标签 |

## 8. 验收与指标口径

功能验收：

- 上传：init → 上传部分分片 → 中断 → 续传 → complete，视频状态正确。
- 审核：complete 后自动进入转码/审核，状态可查；失败可重试并进入死信。
- 分类：树形结构正确，Redis 命中后数据库无递归查询。
- 统计：事件发生后 Redis 计数增加，定时任务落库，报表可查。

性能验收建议在同一环境（如 4C8G、单机 Docker）下记录：

- 上传：1GB / 10GB 文件、弱网中断后续传，记录成功率和耗时。
- 审核流水线：固定模拟转码耗时，记录吞吐（条/分钟）、`complete` 到 `PENDING_REVIEW` 的 P50/P95、任务成功率、重试分布与死信率；增加消费者实例验证吞吐扩展。
- 读接口：用 k6/JMeter 压视频列表、详情、统计接口，记录 QPS、P95/P99；这部分只代表后台读路径性能。
- 分类菜单：分别压数据库递归查询与 Redis 缓存版本，记录优化前后 P95。

指标口径说明：审核操作由少数运营人员触发，不应以 QPS 衡量审核本身；QPS 只用于读接口和缓存优化说明，流水线看吞吐、时延、可靠性。

简历措辞建议（有实测再写数字）：

- “基于 MinIO multipart 实现分片上传与断点续传，支持 10GB 级文件，分片失败可重试。”
- “通过 RabbitMQ 异步解耦转码与审核，任务状态可追踪、消费幂等，端到端 P95 实测 XX 秒。”
- “多消费者横向扩展，审核吞吐从 XX 条/分钟提升到 XX 条/分钟。”
- “Redis 缓存分类树与报表预计算，后台读接口 P95 从 XX ms 降至 XX ms。”

未完成压测前，不建议写死 99%+、1000+ QPS、<5s、80% 等数字；审核吞吐必须注明模拟转码耗时口径。

## 9. 风险与对策

| 风险 | 对策 |
| --- | --- |
| JPA → MyBatis-Plus 迁移面大 | 已完成：认证/用户迁移到 MyBatis-Plus，JPA 已移除 |
| Kafka 与 RabbitMQ 并存 | 已完成：Kafka 已移除，只保留 RabbitMQ |
| 真实转码依赖 ffmpeg | demo 先模拟转码，简历写“转码任务调度”而非“视频编码实现” |
| 真实 AI 审核依赖外部服务 | 审核策略接口化，demo 用规则/模拟实现 |
| 无前端，上传演示不便 | 用 Knife4j / curl / Postman 演示；如需要再加极简页 |
| 指标不可复现 | 固定压测环境与脚本，记录原始结果 |

## 10. 目录规划

```
src/main/java/com/high
├── common        # Result / 异常 / 通用 DTO
├── config        # 全局配置：MyBatis-Plus、MinIO、RabbitMQ、Knife4j、调度
├── auth          # 认证模块：controller/service/entity/mapper/util/interceptor/config
├── video         # 视频与分片上传
├── category      # 分类与树缓存
├── tag           # 内容标签与风险标签
├── review        # 审核任务、机器初审与命中片段
└── stats         # 统计与预计算
```

## 11. 下一步

Phase 1–12 已完成；正式压测暂缓，后续可选真实 ffmpeg 转码和真实 AI 审核服务。

## 12. 完成情况

截至 2026-12-03：

| 阶段 | 状态 | 说明 |
| --- | --- | --- |
| Phase 0 | 已完成 | 从 `master` 切出 `feature/shortvideo` 分支 |
| Phase 1 | 已完成 | MyBatis-Plus / MinIO / RabbitMQ 依赖与配置、docker-compose、建表 SQL |
| Phase 2 | 已完成 | 分片上传、断点续传、合并/中止、视频分页与详情 |
| Phase 3 | 已完成 | RabbitMQ 转码/审核、状态追踪、Spring Retry 重试、死信、幂等 |
| Phase 4 | 已完成 | 分类 CRUD、Redis 分类树缓存、变更失效、删除保护 |
| Phase 5 | 已完成 | Redis 统计计数、概览/分类/趋势、定时与手动落库、DB 回退 |
| Phase 6 | 已完成 | `scripts/benchmark.js`、`scripts/upload-smoke.sh`、README 已补齐；正式压测暂缓 |
| Phase 7 | 已完成 | 认证迁移到 MyBatis-Plus 并收敛到 `com.high.auth`，移除 JPA / Kafka / 订单缓存历史模块，controller 只依赖 service，测试收敛为 21 个单元测试 |
| Phase 8 | 已完成 | Vue 3 + Vite 控制台：登录、视频分片上传/断点续传、分类树、审核抽屉、统计仪表盘；headless Edge 验证通过 |
| Phase 9 | 已完成 | 默认转到 PENDING_REVIEW 人工复审；支持通过/驳回、下架/重新上架，人工操作写入 review_record |
| Phase 10 | 已完成 | 内容/风险标签管理、上传打内容标签、驳回风险标签必填并快照到 review_record |
| Phase 11 | 已完成 | MinIO 预签名播放、规则模拟机器初审、review_finding 违规片段与点击定位 |
| Phase 12 | 已完成 | 16MB 分片、3 路并发、5 分钟上传超时、MEDIUMTEXT 分片清单；播放地址 30 分钟并自动续期/恢复位置 |

本机单实例单次验证参考值（不是正式压测结论）：

- 分类树首次未命中约 45ms，缓存命中约 8.7ms
- 统计概览（Redis）约 11ms，分类统计约 7.9ms，DB 回退约 25ms
- 10MB 文件分两片上传成功，审核流水线约 1–2 秒完成（模拟转码）
- Vue 控制台通过 headless Edge 验证登录、仪表盘、视频、分类、审核抽屉，并完成一次 UI 端分片上传

剩余工作：

- 用 k6 / JMeter 做正式压测（暂缓），按实测结果校准简历数字
- 可选：真实 ffmpeg 转码、真实 AI 审核服务
- 可选：前端细粒度权限、国际化、生产 Nginx 部署
