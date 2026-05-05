package com.high;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class HighApplication {


    public static void main(String[] args) {
        SpringApplication.run(HighApplication.class, args);
        System.out.println("文档地址: http://localhost:8080/doc.html");
    }

}
