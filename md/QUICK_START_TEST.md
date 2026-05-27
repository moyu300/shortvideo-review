# 快速开始 - 多级缓存测试

## 🚀 3步运行测试

### 第1步：启动Redis
```bash
redis-server
```

### 第2步：确保MySQL正在运行
```bash
# Windows服务
net start MySQL80

# 或者检查MySQL是否运行
mysql -u root -p
```

### 第3步：运行测试

**在IDEA中：**
1. 打开 `src/test/java/com/high/MultiLevelCacheTest.java`
2. 点击类名左侧的绿色运行按钮
3. 选择 "Run 'MultiLevelCacheTest'"

**或使用Maven命令：**
```bash
mvn test -Dtest=MultiLevelCacheTest
```

## ✅ 预期结果

所有8个测试用例应该全部通过：
- ✓ 测试1：首次查询应访问数据库
- ✓ 测试2：二次查询应命中L1缓存
- ✓ 测试3：验证Redis中存在缓存数据
- ✓ 测试4：更新用户应更新缓存
- ✓ 测试5：删除用户应清除缓存
- ✓ 测试6：清除所有缓存
- ✓ 测试7：并发查询测试
- ✓ 测试8：查询不存在的用户

## 📖 详细说明

查看完整文档：[MULTI_LEVEL_CACHE_TEST_README.md](MULTI_LEVEL_CACHE_TEST_README.md)
