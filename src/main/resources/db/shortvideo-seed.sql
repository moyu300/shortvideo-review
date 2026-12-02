-- 短视频审核后台种子数据（幂等，可重复执行）
SET NAMES utf8mb4;

INSERT INTO user (id, username, password, message)
VALUES (1000, 'smoke', '123456', 'smoke test'),
       (1001, 'admin', 'admin123', 'admin')
ON DUPLICATE KEY UPDATE username = VALUES(username),
                        password = VALUES(password),
                        message = VALUES(message);

INSERT INTO category (id, parent_id, name, level, sort, status)
VALUES (100, 0, 'Movies', 1, 1, 1),
       (101, 100, 'Action', 2, 0, 1),
       (102, 0, 'Music', 1, 0, 1)
ON DUPLICATE KEY UPDATE name = VALUES(name),
                        level = VALUES(level),
                        sort = VALUES(sort),
                        status = VALUES(status);
