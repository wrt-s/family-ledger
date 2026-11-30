package com.family.ledger.app.config;

import com.family.ledger.common.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * JWT 工具独立配置。不放进 SecurityConfig 是为了打破循环依赖：
 * SecurityConfig 需要注入 JwtAuthenticationFilter，
 * 而 Filter 又需要 JwtTokenProvider —— 若 Provider 定义在 SecurityConfig 中就会成环。
 */
@Configuration
public class JwtProviderConfig {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expire-hours:24}")
    private long expireHours;

    @Bean
    public JwtTokenProvider jwtTokenProvider() {
        return new JwtTokenProvider(jwtSecret, expireHours * 3600_000L);
    }
}
