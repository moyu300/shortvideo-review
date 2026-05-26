# Knife4j API文档访问指南

## 文档访问地址

启动应用后，可以通过以下地址访问API文档：

### 主要文档地址
- **Knife4j文档**: http://localhost:8080/doc.html
- **Swagger UI**: http://localhost:8080/swagger-ui.html
- **OpenAPI JSON**: http://localhost:8080/v3/api-docs

## 如果文档无法访问，请检查：

### 1. 应用是否正常启动
```bash
# 检查控制台输出是否有错误
# 确认看到 "Started HighApplication" 字样
```

### 2. 端口是否正确
```yaml
# 在 application.yaml 中确认端口配置
server:
  port: 8080  # 默认端口
```

### 3. Redis服务是否运行
```bash
# JWT功能需要Redis，确保Redis正在运行
# Windows: redis-server.exe
# Linux/Mac: redis-server
```

### 4. 数据库连接是否正常
```yaml
# 确认MySQL配置正确
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/high
    username: root
    password: root
```

## 文档分组说明

优化后的文档包含以下分组：

1. **认证管理** - `/auth/**` 
   - 用户登录
   - 刷新令牌
   - 用户登出

2. **测试接口** - `/test/**`
   - 基础测试接口

3. **受保护资源** - `/protected/**`
   - 用户信息获取
   - 受保护接口测试

4. **全部接口** - `/**`
   - 所有接口的完整列表

## 常见问题

### Q: 访问doc.html显示404
A: 检查以下几点：
- 应用是否完全启动成功
- 端口是否为8080
- 浏览器缓存问题（尝试Ctrl+F5强制刷新）

### Q: 文档中没有显示JWT相关接口
A: 确认：
- AuthController.java 文件存在且无编译错误
- @Tag 和 @Operation 注解正确添加
- 应用重新启动

### Q: 接口测试时返回401未授权
A: 这是正常的，因为：
- `/auth/login` 和 `/auth/refresh` 不需要Token
- 其他接口需要在Header中添加 `Authorization: Bearer {token}`

## 快速测试流程

1. **启动应用**
2. **访问 http://localhost:8080/doc.html**
3. **找到"认证管理"分组**
4. **测试登录接口** `/auth/login`
5. **复制返回的accessToken**
6. **在其他接口中点击"Authorize"按钮**
7. **输入 `Bearer {你的token}`**
8. **测试受保护接口**

## 调试建议

如果仍然无法访问文档，可以：

1. 查看应用启动日志
2. 检查是否有Bean创建失败
3. 确认Maven依赖正确下载
4. 尝试清理并重新编译项目：
   ```bash
   mvn clean compile
   mvn spring-boot:run
   ```
