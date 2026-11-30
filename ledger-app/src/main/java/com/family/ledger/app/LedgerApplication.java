package com.family.ledger.app;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

// 显式扫描 common 包，否则 GlobalExceptionHandler 等公共组件不在 app 启动类的默认扫描范围内
@SpringBootApplication(scanBasePackages = "com.family.ledger")
@EnableScheduling
@MapperScan({
        "com.family.ledger.app.auth.mapper",
        "com.family.ledger.app.family.mapper",
        "com.family.ledger.app.ledger.mapper",
        "com.family.ledger.app.transaction.mapper",
        "com.family.ledger.app.budget.mapper",
        "com.family.ledger.app.aa.mapper",
        "com.family.ledger.app.recurring.mapper",
        "com.family.ledger.app.notification.mapper"
})
public class LedgerApplication {
    public static void main(String[] args) {
        SpringApplication.run(LedgerApplication.class, args);
    }
}
