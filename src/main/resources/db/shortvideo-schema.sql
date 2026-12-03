-- 短视频审核后台建表脚本
-- 使用方式：mysql -u root -p high < src/main/resources/db/shortvideo-schema.sql

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS user
(
    id       BIGINT       NOT NULL COMMENT '主键',
    username VARCHAR(255)          DEFAULT NULL COMMENT '用户名',
    password VARCHAR(255)          DEFAULT NULL COMMENT '密码（演示环境明文）',
    message  VARCHAR(255)          DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='运营账号';

CREATE TABLE IF NOT EXISTS user_token
(
    id                   BIGINT       NOT NULL COMMENT '主键',
    user_id              BIGINT       NOT NULL COMMENT '用户ID',
    access_token         VARCHAR(500) NOT NULL COMMENT '访问令牌',
    refresh_token        VARCHAR(500) NOT NULL COMMENT '刷新令牌',
    access_token_expiry  DATETIME     NOT NULL COMMENT '访问令牌过期时间',
    refresh_token_expiry DATETIME     NOT NULL COMMENT '刷新令牌过期时间',
    create_time          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time          DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_token_user (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='登录令牌';

CREATE TABLE IF NOT EXISTS video
(
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    title        VARCHAR(200) NOT NULL COMMENT '标题',
    description  VARCHAR(1000)         DEFAULT NULL COMMENT '描述',
    category_id  BIGINT                DEFAULT NULL COMMENT '分类ID',
    bucket       VARCHAR(64)  NOT NULL COMMENT 'MinIO bucket',
    object_key   VARCHAR(500) NOT NULL COMMENT 'MinIO objectKey',
    file_name    VARCHAR(255) NOT NULL COMMENT '原始文件名',
    content_type VARCHAR(128)          DEFAULT NULL COMMENT 'MIME 类型',
    size_bytes   BIGINT       NOT NULL DEFAULT 0 COMMENT '文件大小',
    duration_sec INT                   DEFAULT NULL COMMENT '时长（秒）',
    status       VARCHAR(20)  NOT NULL DEFAULT 'UPLOADING'
        COMMENT 'UPLOADING/UPLOADED/TRANSCODING/REVIEWING/PENDING_REVIEW/PUBLISHED/REJECTED/TAKEN_DOWN/FAILED',
    uploader_id  BIGINT                DEFAULT NULL COMMENT '上传人',
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_video_status (status),
    KEY idx_video_category (category_id),
    KEY idx_video_uploader (uploader_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='视频';

CREATE TABLE IF NOT EXISTS video_upload_session
(
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    upload_id      VARCHAR(200) NOT NULL COMMENT 'MinIO multipart uploadId',
    video_id       BIGINT       NOT NULL COMMENT '视频ID',
    file_name      VARCHAR(255) NOT NULL COMMENT '文件名',
    size_bytes     BIGINT       NOT NULL DEFAULT 0 COMMENT '文件大小',
    chunk_size     INT          NOT NULL COMMENT '分片大小（字节）',
    total_parts    INT          NOT NULL COMMENT '分片总数',
    uploaded_parts MEDIUMTEXT            DEFAULT NULL COMMENT '已上传分片及 ETag（JSON，支持万片级）',
    status         VARCHAR(20)  NOT NULL DEFAULT 'UPLOADING'
        COMMENT 'UPLOADING/COMPLETED/ABORTED/EXPIRED',
    expire_time    DATETIME              DEFAULT NULL COMMENT '会话过期时间',
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_upload_id (upload_id),
    KEY idx_session_video (video_id),
    KEY idx_session_status (status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='视频分片上传会话';

CREATE TABLE IF NOT EXISTS category
(
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    parent_id   BIGINT       NOT NULL DEFAULT 0 COMMENT '父分类，0 表示根',
    name        VARCHAR(100) NOT NULL COMMENT '分类名',
    level       INT          NOT NULL DEFAULT 1 COMMENT '层级',
    sort        INT          NOT NULL DEFAULT 0 COMMENT '排序',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1 启用 0 停用',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_category_parent (parent_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='视频分类';

CREATE TABLE IF NOT EXISTS review_task
(
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    video_id    BIGINT      NOT NULL COMMENT '视频ID',
    task_type   VARCHAR(20) NOT NULL COMMENT 'TRANSCODE/REVIEW',
    status      VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        COMMENT 'PENDING/RUNNING/SUCCESS/FAILED',
    attempts    INT         NOT NULL DEFAULT 0 COMMENT '重试次数',
    error_msg   VARCHAR(1000)        DEFAULT NULL COMMENT '错误信息',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_task_video (video_id),
    KEY idx_task_status (status)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='异步审核任务';

CREATE TABLE IF NOT EXISTS review_record
(
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    video_id    BIGINT       NOT NULL COMMENT '视频ID',
    review_type VARCHAR(20)  NOT NULL COMMENT 'AUTO/MANUAL',
    result      VARCHAR(20)  NOT NULL COMMENT 'PASS/REJECT',
    reason      VARCHAR(1000)         DEFAULT NULL COMMENT '审核意见',
    risk_tags   VARCHAR(500)          DEFAULT NULL COMMENT '驳回风险标签快照',
    reviewer_id BIGINT                DEFAULT NULL COMMENT '人工审核人',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_record_video (video_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='审核记录';

CREATE TABLE IF NOT EXISTS review_finding
(
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    video_id    BIGINT      NOT NULL COMMENT '视频ID',
    record_id   BIGINT      NOT NULL COMMENT '审核记录ID',
    tag_id      BIGINT               DEFAULT NULL COMMENT '风险标签ID',
    label       VARCHAR(64) NOT NULL COMMENT '命中标签名',
    start_sec   INT         NOT NULL DEFAULT 0 COMMENT '违规开始秒数',
    end_sec     INT         NOT NULL DEFAULT 0 COMMENT '违规结束秒数',
    confidence  INT         NOT NULL DEFAULT 0 COMMENT '置信度 0-100',
    provider    VARCHAR(20) NOT NULL DEFAULT 'SIMULATED' COMMENT '审核来源',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_finding_video (video_id),
    KEY idx_finding_record (record_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='机器审核命中片段';

CREATE TABLE IF NOT EXISTS tag
(
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    type        VARCHAR(16) NOT NULL COMMENT 'CONTENT 内容标签 / RISK 风险标签',
    group_code  VARCHAR(32) NOT NULL COMMENT '分组编码',
    name        VARCHAR(64) NOT NULL COMMENT '标签名',
    severity    VARCHAR(16)          DEFAULT NULL COMMENT '风险等级 BLOCK/HIGH/MEDIUM/LOW',
    status      TINYINT     NOT NULL DEFAULT 1 COMMENT '1 启用 0 停用',
    sort        INT         NOT NULL DEFAULT 0 COMMENT '排序',
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tag_type_name (type, name),
    KEY idx_tag_type_group (type, group_code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='视频标签与风险标签';

CREATE TABLE IF NOT EXISTS video_tag
(
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
    video_id    BIGINT   NOT NULL COMMENT '视频ID',
    tag_id      BIGINT   NOT NULL COMMENT '标签ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_video_tag (video_id, tag_id),
    KEY idx_video_tag_tag (tag_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='视频标签关联';

CREATE TABLE IF NOT EXISTS stat_daily
(
    id           BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
    stat_date    DATE     NOT NULL COMMENT '统计日期',
    category_id  BIGINT   NOT NULL DEFAULT 0 COMMENT '分类，0 表示全部',
    upload_count INT      NOT NULL DEFAULT 0 COMMENT '上传数',
    pass_count   INT      NOT NULL DEFAULT 0 COMMENT '通过数',
    reject_count INT      NOT NULL DEFAULT 0 COMMENT '驳回数',
    create_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_stat_date_category (stat_date, category_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='按日统计';
