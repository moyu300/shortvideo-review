package com.high.service;

import com.high.entity.User;
import com.high.repository.TestRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class TestService {


    private final TestRepository testRepository;

    public TestService(TestRepository testRepository) {
        this.testRepository = testRepository;
    }


    public List<User> allUser() {
        return testRepository.findAll();
    }

    /**
     * 根据ID查询用户（使用多级缓存）
     */
    @Cacheable(value = "users", key = "#id")
    public User getUserById(Long id) {
        System.out.println("[数据库查询] 正在从数据库查询用户ID: " + id);
        Optional<User> user = testRepository.findById(id);
        return user.orElse(null);
    }

    /**
     * 更新用户信息（更新缓存）
     */
    @CachePut(value = "users", key = "#user.id")
    public User updateUser(User user) {
        System.out.println("[数据库更新] 正在更新用户ID: " + user.getId());
        return testRepository.save(user);
    }

    /**
     * 删除用户（清除缓存）
     */
    @CacheEvict(value = "users", key = "#id")
    public void deleteUser(Long id) {
        System.out.println("[数据库删除] 正在删除用户ID: " + id);
        testRepository.deleteById(id);
    }

    /**
     * 清除所有用户缓存
     */
    @CacheEvict(value = "users", allEntries = true)
    public void clearAllUserCache() {
        System.out.println("[缓存清除] 清除所有用户缓存");
    }
}
