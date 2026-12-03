-- 大文件分片清单扩容（已有数据库执行一次）
-- 使用方式：mysql -u root -p high < src/main/resources/db/shortvideo-large-upload-migration.sql
-- TEXT 上限 64KB，10GB 按 8MB 分片约 1280 片、按 16MB 约 640 片；MEDIUMTEXT 可容纳万片级。

SET NAMES utf8mb4;

ALTER TABLE video_upload_session
    MODIFY COLUMN uploaded_parts MEDIUMTEXT DEFAULT NULL COMMENT '已上传分片及 ETag（JSON，支持万片级）';
