package com.high.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@Tag(name = "系统诊断")
@RestController
@RequestMapping("/system")
public class SystemController {

    @Operation(summary = "检查API文档配置")
    @GetMapping("/check-docs")
    public Map<String, Object> checkDocs() {
        Map<String, Object> result = new HashMap<>();
        result.put("status", "ok");
        result.put("message", "如果能看到这个响应，说明应用正常运行");
        result.put("docsUrls", Map.of(
                "knife4j", "http://localhost:8080/doc.html",
                "swagger", "http://localhost:8080/swagger-ui.html",
                "openapi", "http://localhost:8080/v3/api-docs"
        ));
        return result;
    }
}
