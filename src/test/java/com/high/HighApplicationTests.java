package com.high;

import java.util.HashMap;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import jakarta.annotation.Resource;

@SpringBootTest(classes = HighApplication.class)
@ActiveProfiles("mail")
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

    @Autowired
    private JavaMailSender mailSender;
    @Test
    public void testQQMail(){
        String path = "com.high.controller.TestController.get";
        Exception ex = new Exception("测试异常");
        // 从环境变量读取发件人和收件人，避免在代码中硬编码敏感信息
//        String from = System.getenv("ALERT_MAIL_USERNAME");
//        String to = System.getenv("ALERT_MAIL_TO"); // 多个收件人用逗号分隔
//        if (from == null || from.isBlank() || to == null || to.isBlank()) {
//            System.out.println("缺少邮件配置环境变量 ALERT_MAIL_USERNAME 或 ALERT_MAIL_TO，取消发送。");
//            return;
//        }
        String from = "3234908165@qq.com";
        String to = "3234908165@qq.com";

        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(from);
            msg.setTo(to.split("\\s*,\\s*"));
            msg.setSubject("[High] 系统异常告警");
            msg.setText("path=" + path + "\nerror=" + ex.getClass().getName() + "\nmsg=测试异常");
            mailSender.send(msg);
            System.out.println("邮件发送成功 -> from=" + from + " to=" + to);
        } catch (Exception e) {
            System.err.println("邮件发送失败：" + (e.getMessage() == null ? e.toString() : (e.getMessage().length() > 200 ? e.getMessage().substring(0,200)+"..." : e.getMessage())));
        }
    }
}
