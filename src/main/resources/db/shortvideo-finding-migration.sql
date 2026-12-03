-- 机器审核命中片段增量脚本（已有数据库执行一次）
-- 使用方式：mysql -u root -p high < src/main/resources/db/shortvideo-finding-migration.sql

SET NAMES utf8mb4;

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
