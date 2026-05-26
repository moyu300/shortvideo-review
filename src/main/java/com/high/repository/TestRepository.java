package com.high.repository;

import com.high.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TestRepository extends JpaRepository<User, Long> {

    User findByUsername(String username);
}
