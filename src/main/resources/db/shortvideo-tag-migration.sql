-- 标签功能增量脚本（已有数据库执行一次）
-- 使用方式：mysql -u root -p high < src/main/resources/db/shortvideo-tag-migration.sql

SET NAMES utf8mb4;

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

ALTER TABLE review_record
    ADD COLUMN risk_tags VARCHAR(500) DEFAULT NULL COMMENT '驳回风险标签快照' AFTER reason;
