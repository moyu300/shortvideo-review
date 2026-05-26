package com.high.repository;

import com.high.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TestRepository extends JpaRepository<User, Long> {

    User findByUsername(String username);
}
