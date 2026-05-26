package com.high.repository;

import com.high.entity.UserToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface UserTokenRepository extends JpaRepository<UserToken, Long> {
    
    Optional<UserToken> findByUserId(Long userId);
    
    Optional<UserToken> findByAccessToken(String accessToken);
    
    Optional<UserToken> findByRefreshToken(String refreshToken);
    
    void deleteByUserId(Long userId);
}
