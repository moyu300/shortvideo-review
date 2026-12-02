package com.high.auth.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.high.auth.entity.User;
import com.high.auth.entity.UserToken;
import com.high.auth.mapper.UserMapper;
import com.high.auth.mapper.UserTokenMapper;
import com.high.auth.util.JwtUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class AuthService {

    private final UserMapper userMapper;
    private final UserTokenMapper userTokenMapper;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redisTemplate;

    public AuthService(UserMapper userMapper, UserTokenMapper userTokenMapper,
                       JwtUtil jwtUtil, StringRedisTemplate redisTemplate) {
        this.userMapper = userMapper;
        this.userTokenMapper = userTokenMapper;
        this.jwtUtil = jwtUtil;
        this.redisTemplate = redisTemplate;
    }

    @Transactional
    public Map<String, Object> login(String username, String password) {
        User user = userMapper.selectOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, username)
                .last("LIMIT 1"));
        if (user == null || !password.equals(user.getPassword())) {
            throw new RuntimeException("用户名或密码错误");
        }

        String accessToken = jwtUtil.generateAccessToken(user.getId(), user.getUsername());
        String refreshToken = jwtUtil.generateRefreshToken(user.getId(), user.getUsername());

        saveTokenToDatabase(user.getId(), accessToken, refreshToken);
        saveTokenToRedis(user.getId(), accessToken, refreshToken);

        Map<String, Object> result = new HashMap<>();
        result.put("accessToken", accessToken);
        result.put("refreshToken", refreshToken);
        result.put("userId", user.getId());
        result.put("username", user.getUsername());
        return result;
    }

    @Transactional
    public Map<String, Object> refreshToken(String refreshToken) {
        UserToken userToken = userTokenMapper.selectByRefreshToken(refreshToken);
        if (userToken == null) {
            throw new RuntimeException("无效的刷新令牌");
        }

        if (jwtUtil.isTokenExpired(refreshToken)) {
            userTokenMapper.deleteByUserId(userToken.getUserId());
            deleteTokenFromRedis(userToken.getUserId());
            throw new RuntimeException("刷新令牌已过期，请重新登录");
        }

        User user = userMapper.selectById(userToken.getUserId());
        if (user == null) {
            throw new RuntimeException("用户不存在");
        }

        String newAccessToken = jwtUtil.generateAccessToken(user.getId(), user.getUsername());
        String newRefreshToken = jwtUtil.generateRefreshToken(user.getId(), user.getUsername());

        saveTokenToDatabase(user.getId(), newAccessToken, newRefreshToken);
        saveTokenToRedis(user.getId(), newAccessToken, newRefreshToken);

        Map<String, Object> result = new HashMap<>();
        result.put("accessToken", newAccessToken);
        result.put("refreshToken", newRefreshToken);
        return result;
    }

    @Transactional
    public void logout(String accessToken) {
        UserToken userToken = userTokenMapper.selectByAccessToken(accessToken);
        if (userToken != null) {
            userTokenMapper.deleteByUserId(userToken.getUserId());
            deleteTokenFromRedis(userToken.getUserId());
        }
    }

    private void saveTokenToDatabase(Long userId, String accessToken, String refreshToken) {
        userTokenMapper.deleteByUserId(userId);

        UserToken userToken = new UserToken();
        userToken.setUserId(userId);
        userToken.setAccessToken(accessToken);
        userToken.setRefreshToken(refreshToken);
        userToken.setAccessTokenExpiry(LocalDateTime.now().plusSeconds(3600));
        userToken.setRefreshTokenExpiry(LocalDateTime.now().plusSeconds(604800));
        userToken.setCreateTime(LocalDateTime.now());
        userToken.setUpdateTime(LocalDateTime.now());
        userTokenMapper.insert(userToken);
    }

    private void saveTokenToRedis(Long userId, String accessToken, String refreshToken) {
        redisTemplate.opsForValue().set("token:access:" + userId, accessToken, 1, TimeUnit.HOURS);
        redisTemplate.opsForValue().set("token:refresh:" + userId, refreshToken, 7, TimeUnit.DAYS);
    }

    private void deleteTokenFromRedis(Long userId) {
        redisTemplate.delete("token:access:" + userId);
        redisTemplate.delete("token:refresh:" + userId);
    }
}
