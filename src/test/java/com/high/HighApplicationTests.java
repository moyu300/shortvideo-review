package com.high;

import java.util.HashMap;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.annotation.Resource;

@SpringBootTest(classes = HighApplication.class)
class HighApplicationTests {

    @Resource
    private RestTemplate restTemplate;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public void callPython() {
        String url = "http://127.0.0.1:8000/";
        // 发送 GET 请求，返回 JSON 格式
        JsonNode response = restTemplate.getForObject(url, JsonNode.class);
        if (response != null) {
            System.out.println(response.toPrettyString());
        } else {
            System.out.println("请求失败");
        }
    }
    @Test
    public void contextLoads() {
        System.out.println("当前时间：" + LocalDateTime.now());
    }

    @Test
    public void redisTest() {
        stringRedisTemplate.opsForValue().set("test", "hello world");
        HashMap<String, String> map = new HashMap<>();
        map.put("name", "张三");
        map.put("age", "18");
        stringRedisTemplate.opsForHash().putAll("hash", map);
    }

    @Test
    public void testRedisZSET() {
    }
}
