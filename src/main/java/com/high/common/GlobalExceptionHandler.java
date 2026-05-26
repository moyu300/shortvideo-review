package com.high.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;


@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(NoResourceFoundException.class)
    public void handleNoResourceFound(NoResourceFoundException ex, HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri.contains("favicon.ico")) {
            log.debug("favicon.ico not found, ignored");
        } else {
            log.warn("Static resource not found: {}", uri);
        }
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            MethodArgumentNotValidException.class,
            BindException.class,
            ConstraintViolationException.class,
            HttpMessageNotReadableException.class
    })
    public Result<Void> handleBadRequest(Exception ex, HttpServletRequest request) {
        // 4xx: 记录告警日志即可，避免刷屏
        log.warn("参数异常 path={}, type={}, msg={}",
                request.getRequestURI(),
                ex.getClass().getSimpleName(),
                safeMessage(ex.getMessage()));
        return Result.error(ResultCode.PARAM_ERROR.getCode(), "请求参数不合法");
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception ex, HttpServletRequest request) {
        // 5xx: 打完整堆栈便于排障
        log.error("系统异常 path={}, type={}",
                request.getRequestURI(),
                ex.getClass().getName(),
                ex);
        return Result.error(ResultCode.ERROR.getCode(), "服务器内部错误");
    }

    private String safeMessage(String message) {
        if (message == null) {
            return "";
        }
        // 简单长度限制，避免把大段异常原文写入日志
        return message.length() > 200 ? message.substring(0, 200) + "..." : message;
    }
}

