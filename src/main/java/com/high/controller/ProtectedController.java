package com.high.controller;

import com.high.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "受保护资源")
@RestController
@RequestMapping("/protected")
public class ProtectedController {

    @Operation(summary = "获取用户信息")
    @GetMapping("/userinfo")
    public Result<String> getUserInfo(HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("userId");
        String username = (String) request.getAttribute("username");
        return Result.success("获取成功", "用户ID: " + userId + ", 用户名: " + username);
    }

    @Operation(summary = "测试受保护接口")
    @GetMapping("/test")
    public Result<String> testProtected() {
        return Result.success("访问成功", "这是一个受JWT保护的接口");
    }
}
