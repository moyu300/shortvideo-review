package com.high.service;

import com.high.entity.User;
import com.high.repository.TestRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TestService {


    private final TestRepository testRepository;

    public TestService(TestRepository testRepository) {
        this.testRepository = testRepository;
    }


    public List<User> allUser() {
        return testRepository.findAll();
    }

}
