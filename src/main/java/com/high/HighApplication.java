package com.high;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

//@EnableCaching // 启用Spring Cache缓存功能
@SpringBootApplication
public class HighApplication {


    public static void main(String[] args) {
        SpringApplication.run(HighApplication.class, args);
        System.out.println("========================================");
        System.out.println("应用启动成功！");
        System.out.println("Knife4j文档地址: http://localhost:8080/doc.html");
        System.out.println("========================================");
    }

}
