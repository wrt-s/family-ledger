package com.family.ledger.app.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Set;

/**
 * 安全加固门禁。
 *
 * 两种启用方式：
 * 1. profile=prod/production —— 自动强制加固（弱密钥直接拒绝启动）
 * 2. app.security.harden=true —— 任意环境手动开启（如预发环境自测）
 *
 * 加固项：JWT 密钥强度、CORS 通配拦截、Swagger 关闭、SQL 日志关闭由各自配置负责，
 * 这里统一在启动时校验并打印状态，避免"以为加固了其实没生效"。
 */
@Slf4j
@Component
public class ProdSecurityValidator implements ApplicationRunner {

    private static final Set<String> FORBIDDEN_SECRETS = Set.of(
            "family-ledger-dev-secret-key-change-me-in-production",
            "test-secret-key-for-context-loading-only-123456",
            "change-me"
    );

    private final Environment environment;

    @Value("${jwt.secret:}")
    private String jwtSecret;

    @Value("${app.cors.allowed-origins:*}")
    private String corsOrigins;

    @Value("${springdoc.api-docs.enabled:true}")
    private boolean apiDocsEnabled;

    @Value("${app.security.harden:false}")
    private boolean hardenFlag;

    public ProdSecurityValidator(Environment environment) {
        this.environment = environment;
    }

    private boolean isProd() {
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(p -> "prod".equalsIgnoreCase(p) || "production".equalsIgnoreCase(p));
    }

    private boolean hardened() {
        return isProd() || hardenFlag;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!hardened()) {
            log.warn("安全加固未启用（dev 模式）。生产请用 profile=prod 或 app.security.harden=true");
            return;
        }
        if (jwtSecret == null || jwtSecret.isBlank() || jwtSecret.length() < 32
                || FORBIDDEN_SECRETS.contains(jwtSecret)) {
            throw new IllegalStateException(
                    "安全加固已启用：必须通过环境变量 JWT_SECRET 注入长度≥32 的随机密钥，禁止使用默认值");
        }
        if (corsOrigins == null || corsOrigins.isBlank() || corsOrigins.trim().equals("*")) {
            throw new IllegalStateException(
                    "安全加固已启用：必须通过 CORS_ORIGINS 显式配置允许的前端域名，禁止通配 *");
        }
        if (apiDocsEnabled && isProd()) {
            log.warn("生产环境建议关闭 Swagger：springdoc.api-docs.enabled=false（application-prod.yml 已默认关闭）");
        }
        log.info("安全加固已启用：JWT 密钥强度合格 / CORS 已限定域名 / profile={}",
                Arrays.toString(environment.getActiveProfiles()));
    }
}
