-- 创建测试用户数据
INSERT INTO user (username, password, message) VALUES 
('test', '123456', '测试用户'),
('admin', 'admin123', '管理员用户');

-- 注意：实际使用时请根据具体情况调整密码加密策略
CREATE TABLE user_token
(
    id                   BIGINT       NOT NULL,
    user_id              BIGINT       NOT NULL,
    access_token         VARCHAR(500) NOT NULL,
    refresh_token        VARCHAR(500) NOT NULL,
    access_token_expiry  datetime     NOT NULL,
    refresh_token_expiry datetime     NOT NULL,
    create_time          datetime     NOT NULL,
    update_time          datetime     NOT NULL,
    CONSTRAINT pk_user_token PRIMARY KEY (id)
);