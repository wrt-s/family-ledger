package com.family.ledger.app;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * 上下文加载测试：验证 Spring 配置、Mapper 扫描、租户插件、Security 链能否正常初始化。
 * 用 H2 内存库，不依赖外部 MySQL，便于 CI 环境运行。
 */
@SpringBootTest
@ActiveProfiles("test")
class ApplicationContextTest {

    @Test
    void contextLoads() {
        // 只要上下文能起来即通过
    }
}
