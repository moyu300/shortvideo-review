package com.high;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class HighApplication {


    public static void main(String[] args) {
        SpringApplication.run(HighApplication.class, args);
        System.out.println("========================================");
        System.out.println("应用启动成功！");
        System.out.println("========================================");
    }

}
