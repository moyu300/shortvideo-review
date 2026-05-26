package com.high;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class HighApplication {


    public static void main(String[] args) {
        SpringApplication.run(HighApplication.class, args);
        System.out.println("========================================");
        System.out.println("应用启动成功！");
        System.out.println("Knife4j文档地址: http://localhost:8080/doc.html");
        System.out.println("Swagger UI地址: http://localhost:8080/swagger-ui.html");
        System.out.println("OpenAPI JSON: http://localhost:8080/v3/api-docs");
        System.out.println("========================================");
    }

}
