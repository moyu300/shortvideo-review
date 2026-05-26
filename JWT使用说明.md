# JWT双Token机制使用说明

## 功能概述

本项目已集成JWT双Token机制（Access Token + Refresh Token），并将Token保存到Redis中。

## 技术实现

### 1. 双Token机制
- **Access Token**: 短期令牌，有效期1小时，用于接口访问认证
- **Refresh Token**: 长期令牌，有效期7天，用于刷新Access Token

### 2. Token存储
- **数据库**: UserToken表持久化存储Token信息
- **Redis**: 缓存Token，提高验证性能，支持快速失效

### 3. 安全特性
- Token双重验证（Redis + JWT签名）
- 自动过期检查
- 登出时立即失效Token

## API接口说明

### 1. 用户登录
```
POST /auth/login
Content-Type: application/json

{
  "username": "test",
  "password": "123456"
}

响应:
{
  "code": 200,
  "message": "登录成功",
  "data": {
    "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
    "refreshToken": "eyJhbGciOiJIUzI1NiJ9...",
    "userId": 1,
    "username": "test"
  }
}
```

### 2. 刷新Token
```
POST /auth/refresh
Content-Type: application/json

{
  "refreshToken": "eyJhbGciOiJIUzI1NiJ9..."
}

响应:
{
  "code": 200,
  "message": "刷新成功",
  "data": {
    "accessToken": "新的access token",
    "refreshToken": "新的refresh token"
  }
}
```

### 3. 用户登出
```
POST /auth/logout
Authorization: Bearer {accessToken}

响应:
{
  "code": 200,
  "message": "登出成功",
  "data": null
}
```

### 4. 受保护接口示例
```
GET /protected/userinfo
Authorization: Bearer {accessToken}

响应:
{
  "code": 200,
  "message": "获取成功",
  "data": "用户ID: 1, 用户名: test"
}
```

## 配置说明

在 `application.yaml` 中可以配置JWT相关参数：

```yaml
jwt:
  secret: HighProjectSecretKey2026ForJWTTokenGeneration  # JWT密钥
  access-expiration: 3600000      # Access Token有效期(毫秒)
  refresh-expiration: 604800000   # Refresh Token有效期(毫秒)
```

## 使用流程

1. **登录获取Token**: 调用 `/auth/login` 获取双Token
2. **访问受保护接口**: 在请求头中添加 `Authorization: Bearer {accessToken}`
3. **Token刷新**: 当Access Token过期时，使用Refresh Token调用 `/auth/refresh` 获取新Token
4. **登出**: 调用 `/auth/logout` 使Token立即失效

## 拦截器配置

默认拦截所有路径，以下路径除外：
- `/auth/login` - 登录接口
- `/auth/refresh` - 刷新Token接口  
- `/test/**` - 测试接口

可在 `WebConfig.java` 中修改拦截规则。

## 注意事项

1. 请确保Redis服务正常运行
2. 首次使用前需要在数据库中创建测试用户
3. JWT密钥请在生产环境中使用更复杂的密钥
4. 建议在生产环境中对密码进行加密处理
