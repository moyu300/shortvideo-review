package com.high.auth.controller;

import com.high.auth.service.AuthService;
import com.high.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Getter;
import lombok.Setter;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Tag(name = "认证管理")
@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "用户登录")
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody LoginRequest request) {
        Map<String, Object> tokens = authService.login(request.getUsername(), request.getPassword());
        return Result.success("登录成功", tokens);
    }

    @Operation(summary = "刷新令牌")
    @PostMapping("/refresh")
    public Result<Map<String, Object>> refreshToken(@RequestBody RefreshRequest request) {
        Map<String, Object> tokens = authService.refreshToken(request.getRefreshToken());
        return Result.success("刷新成功", tokens);
    }

    @Operation(summary = "用户登出")
    @PostMapping("/logout")
    public Result<Void> logout(@RequestHeader("Authorization") String authorization) {
        String accessToken = authorization.replace("Bearer ", "");
        authService.logout(accessToken);
        return Result.success("登出成功", null);
    }

    @Getter
    @Setter
    public static class LoginRequest {
        private String username;
        private String password;

    }

    @Setter
    @Getter
    public static class RefreshRequest {
        private String refreshToken;

    }
}
