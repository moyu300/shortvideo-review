package com.high.service.impl;

import com.high.entity.User;
import com.high.repository.TestRepository;
import com.high.service.TestService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TestServiceImpl implements TestService {

    private final TestRepository testRepository;

    public TestServiceImpl(TestRepository testRepository) {
        this.testRepository = testRepository;
    }

    @Override
    public List<User> allUser() {
        return testRepository.findAll();
    }

}
