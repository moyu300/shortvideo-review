package com.high.service;

import com.high.entity.User;
import com.high.entity.UserToken;
import com.high.repository.TestRepository;
import com.high.repository.UserTokenRepository;
import com.high.util.JwtUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class AuthService {

    private final TestRepository testRepository;
    private final UserTokenRepository userTokenRepository;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redisTemplate;

    public AuthService(TestRepository testRepository, UserTokenRepository userTokenRepository, 
                      JwtUtil jwtUtil, StringRedisTemplate redisTemplate) {
        this.testRepository = testRepository;
        this.userTokenRepository = userTokenRepository;
        this.jwtUtil = jwtUtil;
        this.redisTemplate = redisTemplate;
    }

    @Transactional
    public Map<String, Object> login(String username, String password) {
        User user = testRepository.findByUsername(username);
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
        UserToken userToken = userTokenRepository.findByRefreshToken(refreshToken)
                .orElseThrow(() -> new RuntimeException("无效的刷新令牌"));

        if (jwtUtil.isTokenExpired(refreshToken)) {
            userTokenRepository.deleteByUserId(userToken.getUserId());
            throw new RuntimeException("刷新令牌已过期，请重新登录");
        }

        User user = testRepository.findById(userToken.getUserId())
                .orElseThrow(() -> new RuntimeException("用户不存在"));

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
        UserToken userToken = userTokenRepository.findByAccessToken(accessToken)
                .orElse(null);
        
        if (userToken != null) {
            userTokenRepository.deleteByUserId(userToken.getUserId());
            deleteTokenFromRedis(userToken.getUserId());
        }
    }

    private void saveTokenToDatabase(Long userId, String accessToken, String refreshToken) {
        userTokenRepository.deleteByUserId(userId);

        UserToken userToken = new UserToken();
        userToken.setUserId(userId);
        userToken.setAccessToken(accessToken);
        userToken.setRefreshToken(refreshToken);
        userToken.setAccessTokenExpiry(LocalDateTime.now().plusSeconds(3600));
        userToken.setRefreshTokenExpiry(LocalDateTime.now().plusSeconds(604800));
        userToken.setCreateTime(LocalDateTime.now());
        userToken.setUpdateTime(LocalDateTime.now());
        
        userTokenRepository.save(userToken);
    }

    private void saveTokenToRedis(Long userId, String accessToken, String refreshToken) {
        String accessKey = "token:access:" + userId;
        String refreshKey = "token:refresh:" + userId;
        
        redisTemplate.opsForValue().set(accessKey, accessToken, 1, TimeUnit.HOURS);
        redisTemplate.opsForValue().set(refreshKey, refreshToken, 7, TimeUnit.DAYS);
    }

    private void deleteTokenFromRedis(Long userId) {
        String accessKey = "token:access:" + userId;
        String refreshKey = "token:refresh:" + userId;
        
        redisTemplate.delete(accessKey);
        redisTemplate.delete(refreshKey);
    }
}
