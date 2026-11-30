package com.family.ledger.app;

import com.family.ledger.api.auth.LoginRequest;
import com.family.ledger.api.auth.LoginResponse;
import com.family.ledger.api.auth.RegisterRequest;
import com.family.ledger.api.family.FamilyCreateRequest;
import com.family.ledger.api.family.FamilyVO;
import com.family.ledger.api.ledger.AccountCreateRequest;
import com.family.ledger.api.ledger.BudgetSetRequest;
import com.family.ledger.api.ledger.CategoryCreateRequest;
import com.family.ledger.api.report.ReportOverviewVO;
import com.family.ledger.api.transaction.TransactionCreateRequest;
import com.family.ledger.api.transaction.TransactionVO;
import com.family.ledger.app.auth.AuthService;
import com.family.ledger.app.budget.BudgetService;
import com.family.ledger.app.family.FamilyService;
import com.family.ledger.app.ledger.AccountService;
import com.family.ledger.app.ledger.CategoryService;
import com.family.ledger.app.report.ReportService;
import com.family.ledger.app.transaction.TransactionService;
import com.family.ledger.common.TenantContext;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.family.ledger.api.transaction.TransactionQuery;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 核心业务链路集成测试：注册 → 登录 → 建家庭 → 建账户/分类 → 记账 → 报表。
 * 同时验证租户隔离：切换家庭后查询不到另一家庭的数据。
 */
@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CoreFlowTest {

    @Autowired AuthService authService;
    @Autowired FamilyService familyService;
    @Autowired AccountService accountService;
    @Autowired CategoryService categoryService;
    @Autowired TransactionService transactionService;
    @Autowired BudgetService budgetService;
    @Autowired ReportService reportService;

    private static Long userId;
    private static Long familyId;
    private static Long accountId;
    private static Long categoryId;

    @Test @Order(1)
    void step1_registerAndLogin() {
        RegisterRequest reg = new RegisterRequest();
        reg.setUsername("tester01");
        reg.setPassword("secret123");
        reg.setNickname("测试用户");
        userId = authService.register(reg);
        assertNotNull(userId);

        LoginRequest login = new LoginRequest();
        login.setUsername("tester01");
        login.setPassword("secret123");
        LoginResponse resp = authService.login(login);
        assertNotNull(resp.getToken());
        assertNull(resp.getFamilyId(), "新用户应无家庭");
    }

    @Test @Order(2)
    void step2_createFamily() {
        FamilyCreateRequest req = new FamilyCreateRequest();
        req.setName("测试家庭");
        FamilyVO family = familyService.create(req, userId);
        assertNotNull(family.getId());
        assertNotNull(family.getInviteCode());
        familyId = family.getId();

        // 建立租户上下文，模拟带 token 的请求
        TenantContext.set(familyId, userId, "OWNER");
    }

    @Test @Order(3)
    void step3_createAccountAndCategory() {
        AccountCreateRequest acc = new AccountCreateRequest();
        acc.setName("微信钱包");
        acc.setType("WECHAT");
        acc.setInitialBalanceCent(100000L);
        accountId = accountService.createAccount(acc);

        CategoryCreateRequest cat = new CategoryCreateRequest();
        cat.setName("餐饮");
        cat.setType("EXPENSE");
        categoryId = categoryService.createCategory(cat);

        assertNotNull(accountId);
        assertNotNull(categoryId);
    }

    @Test @Order(4)
    void step4_recordTransaction() {
        TransactionCreateRequest tx = new TransactionCreateRequest();
        tx.setAmountCent(3500L);
        tx.setAccountId(accountId);
        tx.setCategoryId(categoryId);
        tx.setType("EXPENSE");
        tx.setOccurredDate(LocalDate.now());
        tx.setRemark("午餐");
        Long txId = transactionService.create(tx);
        assertNotNull(txId);

        // 验证余额已扣减（默认数据初始化后账户列表含系统默认账户，按 ID 精确查找）
        var accounts = accountService.listAccounts();
        var wallet = accounts.stream().filter(a -> a.getId().equals(accountId)).findFirst().orElseThrow();
        assertEquals(96500L, wallet.getBalanceCent(), "支出后余额应减少 35 元");
    }

    @Test @Order(5)
    void step5_budgetAndReport() {
        BudgetSetRequest budget = new BudgetSetRequest();
        budget.setCategoryId(categoryId);
        budget.setMonth(LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM")));
        budget.setLimitCent(100000L);
        budgetService.set(budget);

        var budgets = budgetService.list(budget.getMonth());
        assertFalse(budgets.isEmpty());
        assertEquals(3500L, budgets.get(0).getSpentCent());

        ReportOverviewVO overview = reportService.overview(budget.getMonth());
        assertEquals(3500L, overview.getTotalExpenseCent());
        assertEquals(1, overview.getTransactionCount());
        assertFalse(overview.getCategoryStats().isEmpty());
    }

    @Test @Order(6)
    void step6_tenantIsolation() {
        // 切换到另一个不存在的家庭 ID，应查不到原家庭数据
        TenantContext.set(999999L, userId, "MEMBER");
        TransactionQuery q = new TransactionQuery();
        q.setMonth(LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM")));
        IPage<TransactionVO> page = transactionService.query(q);
        assertEquals(0, page.getTotal(), "不同家庭之间数据必须隔离");
    }

    @AfterAll
    static void cleanup() {
        TenantContext.clear();
    }
}
