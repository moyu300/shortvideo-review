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



-- 订单表（缓存测试用）
-- 项目开启了 jpa.hibernate.ddl-auto=update，启动时会自动建表；
-- 这份 SQL 用于手动建表 / 造测试数据。
USE high;
CREATE TABLE IF NOT EXISTS t_order
(
    id           BIGINT         NOT NULL AUTO_INCREMENT COMMENT '主键',
    order_no     VARCHAR(64)    NOT NULL COMMENT '订单号，唯一',
    user_id      BIGINT         NOT NULL COMMENT '下单用户ID',
    product_name VARCHAR(128)   NOT NULL COMMENT '商品名称',
    amount       DECIMAL(12, 2) NOT NULL COMMENT '订单金额',
    status       TINYINT        NOT NULL DEFAULT 0 COMMENT '0-待支付 1-已支付 2-已取消',
    create_time  DATETIME       NOT NULL COMMENT '创建时间',
    update_time  DATETIME       NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_user_id (user_id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT '订单表';

-- 测试数据：id=1 故意做成热点数据，方便观察缓存命中
INSERT INTO t_order (order_no, user_id, product_name, amount, status, create_time, update_time)
VALUES ('NO20260917001', 1, 'iPhone 17', 6999.00, 1, NOW(), NOW()),
       ('NO20260917002', 1, 'AirPods Pro', 1899.00, 0, NOW(), NOW()),
       ('NO20260917003', 2, 'MacBook Pro', 14999.00, 1, NOW(), NOW()),
       ('NO20260917004', 2, '机械键盘', 499.00, 2, NOW(), NOW()),
       ('NO20260917005', 3, '显示器', 2199.00, 0, NOW(), NOW());
