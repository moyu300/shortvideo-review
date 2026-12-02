package com.high.auth.config;

import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "jwt")
public class JwtConfig {

    private String secret = "HighProjectSecretKey2026ForJWTTokenGeneration";

    private Long accessExpiration = 3600000L; // 1小时

    private Long refreshExpiration = 604800000L; // 7天
}
