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

INSERT INTO tag (id, type, group_code, name, severity, status, sort)
VALUES (200, 'CONTENT', 'TOPIC', '搞笑', NULL, 1, 0),
       (201, 'CONTENT', 'TOPIC', '美食', NULL, 1, 10),
       (202, 'CONTENT', 'TOPIC', '旅行', NULL, 1, 20),
       (203, 'CONTENT', 'TOPIC', '运动健身', NULL, 1, 30),
       (204, 'CONTENT', 'TOPIC', '音乐', NULL, 1, 40),
       (205, 'CONTENT', 'TOPIC', '舞蹈', NULL, 1, 50),
       (206, 'CONTENT', 'TOPIC', '游戏', NULL, 1, 60),
       (207, 'CONTENT', 'TOPIC', '影视剪辑', NULL, 1, 70),
       (208, 'CONTENT', 'TOPIC', '科技数码', NULL, 1, 80),
       (209, 'CONTENT', 'TOPIC', '知识教育', NULL, 1, 90),
       (210, 'CONTENT', 'TOPIC', '萌宠', NULL, 1, 100),
       (211, 'CONTENT', 'TOPIC', '美妆时尚', NULL, 1, 110),
       (212, 'CONTENT', 'TOPIC', '生活vlog', NULL, 1, 120),
       (213, 'CONTENT', 'TOPIC', '汽车', NULL, 1, 130),
       (214, 'CONTENT', 'TOPIC', '母婴育儿', NULL, 1, 140),
       (215, 'CONTENT', 'FORMAT', '真人出镜', NULL, 1, 0),
       (216, 'CONTENT', 'FORMAT', '动画特效', NULL, 1, 10),
       (217, 'CONTENT', 'FORMAT', '口播', NULL, 1, 20),
       (218, 'CONTENT', 'FORMAT', '剧情', NULL, 1, 30),
       (219, 'CONTENT', 'FORMAT', '教程', NULL, 1, 40),
       (220, 'CONTENT', 'OPERATION', '精选', NULL, 1, 0),
       (221, 'CONTENT', 'OPERATION', '热门', NULL, 1, 10),
       (300, 'RISK', 'ILLEGAL', '涉黄低俗', 'BLOCK', 1, 0),
       (301, 'RISK', 'ILLEGAL', '赌博', 'BLOCK', 1, 10),
       (302, 'RISK', 'ILLEGAL', '毒品', 'BLOCK', 1, 20),
       (303, 'RISK', 'ILLEGAL', '暴力血腥', 'BLOCK', 1, 30),
       (304, 'RISK', 'ILLEGAL', '违禁品', 'BLOCK', 1, 40),
       (305, 'RISK', 'ILLEGAL', '恐怖惊悚', 'HIGH', 1, 50),
       (310, 'RISK', 'VALUE', '封建迷信', 'HIGH', 1, 0),
       (311, 'RISK', 'VALUE', '诱导未成年人', 'HIGH', 1, 10),
       (312, 'RISK', 'VALUE', '制造对立/歧视', 'HIGH', 1, 20),
       (313, 'RISK', 'VALUE', '不良价值观', 'MEDIUM', 1, 30),
       (320, 'RISK', 'COPYRIGHT', '搬运抄袭', 'HIGH', 1, 0),
       (321, 'RISK', 'COPYRIGHT', '影视/音乐版权', 'HIGH', 1, 10),
       (322, 'RISK', 'COPYRIGHT', '肖像/商标侵权', 'HIGH', 1, 20),
       (330, 'RISK', 'AD', '违规广告', 'HIGH', 1, 0),
       (331, 'RISK', 'AD', '虚假宣传', 'HIGH', 1, 10),
       (332, 'RISK', 'AD', '站外导流', 'HIGH', 1, 20),
       (333, 'RISK', 'AD', '二维码/联系方式', 'MEDIUM', 1, 30),
       (340, 'RISK', 'PRIVACY', '个人信息泄露', 'BLOCK', 1, 0),
       (341, 'RISK', 'PRIVACY', '地图或涉密信息', 'BLOCK', 1, 10),
       (350, 'RISK', 'QUALITY', '标题党', 'MEDIUM', 1, 0),
       (351, 'RISK', 'QUALITY', '低质重复', 'MEDIUM', 1, 10),
       (352, 'RISK', 'QUALITY', '画质模糊', 'LOW', 1, 20),
       (353, 'RISK', 'QUALITY', '无意义内容', 'LOW', 1, 30),
       (360, 'RISK', 'ASSIST', '信息不足', 'LOW', 1, 0),
       (361, 'RISK', 'ASSIST', '无法判定', 'LOW', 1, 10)
ON DUPLICATE KEY UPDATE group_code = VALUES(group_code),
                        name = VALUES(name),
                        severity = VALUES(severity),
                        status = VALUES(status),
                        sort = VALUES(sort);
