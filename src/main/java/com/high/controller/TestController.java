package com.high.controller;

import com.high.common.Result;
import com.high.entity.User;
import com.high.service.TestService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/test")
public class TestController {

    private final TestService testService;

    public TestController(TestService testService) {
        this.testService = testService;
    }

   @GetMapping("/{id}")
    public Result<String> get(@PathVariable String id) {
        return Result.success("success", "id: " + id);
    }

    @GetMapping("/all")
    public Result<List<User>> allUser() {
        List<User> list = testService.allUser();
        return Result.success("success", list);
    }

}
