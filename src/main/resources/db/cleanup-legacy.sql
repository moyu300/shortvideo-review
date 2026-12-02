-- 迁移完成后，确认不再需要历史数据时手动执行
-- 旧订单表、JPA 序列表已不再使用
DROP TABLE IF EXISTS t_order;
DROP TABLE IF EXISTS user_seq;
DROP TABLE IF EXISTS user_token_seq;
