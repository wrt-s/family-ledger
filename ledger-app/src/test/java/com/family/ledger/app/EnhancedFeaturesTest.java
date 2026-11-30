package com.family.ledger.app;

import com.family.ledger.api.aa.SettlementCreateRequest;
import com.family.ledger.api.aa.SettlementSummaryVO;
import com.family.ledger.api.auth.LoginResponse;
import com.family.ledger.api.auth.RegisterRequest;
import com.family.ledger.api.family.FamilyCreateRequest;
import com.family.ledger.api.family.FamilyJoinRequest;
import com.family.ledger.api.family.FamilySummaryVO;
import com.family.ledger.api.family.FamilyVO;
import com.family.ledger.api.ledger.AccountCreateRequest;
import com.family.ledger.api.ledger.BudgetSetRequest;
import com.family.ledger.api.ledger.CategoryCreateRequest;
import com.family.ledger.api.report.AccountReconcileVO;
import com.family.ledger.api.transaction.TransactionCreateRequest;
import com.family.ledger.app.aa.AAService;
import com.family.ledger.app.auth.AuthService;
import com.family.ledger.app.budget.BudgetService;
import com.family.ledger.app.family.FamilyService;
import com.family.ledger.app.ledger.AccountService;
import com.family.ledger.app.ledger.CategoryService;
import com.family.ledger.app.report.ReportService;
import com.family.ledger.app.transaction.TransactionService;
import com.family.ledger.common.BizException;
import com.family.ledger.common.TenantContext;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 本轮修复的新增能力测试：预算拦截 / 账单编辑 / AA 结算 / 归档 / 家庭角色与多家庭 */
@SpringBootTest
@ActiveProfiles("test")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class EnhancedFeaturesTest {

    @Autowired AuthService authService;
    @Autowired FamilyService familyService;
    @Autowired AccountService accountService;
    @Autowired CategoryService categoryService;
    @Autowired TransactionService transactionService;
    @Autowired BudgetService budgetService;
    @Autowired ReportService reportService;
    @Autowired AAService aaService;

    private static Long ownerId, memberId, familyId, accountId, categoryId;
    private static final String MONTH = LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM"));

    @Test @Order(1)
    void setup() {
        RegisterRequest r1 = new RegisterRequest();
        r1.setUsername("enh_owner"); r1.setPassword("secret123"); r1.setNickname("户主");
        ownerId = authService.register(r1);
        FamilyCreateRequest fReq = new FamilyCreateRequest();
        fReq.setName("增强测试家庭");
        FamilyVO f = familyService.create(fReq, ownerId);
        familyId = f.getId();
        TenantContext.set(familyId, ownerId, "OWNER");

        AccountCreateRequest acc = new AccountCreateRequest();
        acc.setName("测试现金"); acc.setType("CASH"); acc.setInitialBalanceCent(1000000L);
        accountId = accountService.createAccount(acc);
        CategoryCreateRequest cat = new CategoryCreateRequest();
        cat.setName("测试餐饮"); cat.setType("EXPENSE");
        categoryId = categoryService.createCategory(cat);

        // 第二个成员
        RegisterRequest r2 = new RegisterRequest();
        r2.setUsername("enh_member"); r2.setPassword("secret123"); r2.setNickname("成员");
        memberId = authService.register(r2);
        FamilyJoinRequest join = new FamilyJoinRequest();
        join.setInviteCode(f.getInviteCode());
        familyService.join(join, memberId);
        TenantContext.set(familyId, ownerId, "OWNER");
    }

    @Test @Order(2)
    void budgetBlocksOverspend() {
        BudgetSetRequest b = new BudgetSetRequest();
        b.setCategoryId(categoryId); b.setMonth(MONTH); b.setLimitCent(5000L);
        budgetService.set(b);

        TransactionCreateRequest tx = new TransactionCreateRequest();
        tx.setAmountCent(6000L); tx.setAccountId(accountId); tx.setCategoryId(categoryId);
        tx.setType("EXPENSE");
        assertThrows(BizException.class, () -> transactionService.create(tx), "超预算应被拦截");
    }

    @Test @Order(3)
    void updateTransactionReappliesBalance() {
        TransactionCreateRequest tx = new TransactionCreateRequest();
        tx.setAmountCent(1000L); tx.setAccountId(accountId); tx.setCategoryId(categoryId);
        tx.setType("EXPENSE");
        Long id = transactionService.create(tx);
        long balAfterCreate = accountService.listAccounts().stream()
                .filter(a -> a.getId().equals(accountId)).findFirst().orElseThrow().getBalanceCent();

        tx.setAmountCent(2000L);
        transactionService.update(id, tx);
        long balAfterUpdate = accountService.listAccounts().stream()
                .filter(a -> a.getId().equals(accountId)).findFirst().orElseThrow().getBalanceCent();
        assertEquals(balAfterCreate - 1000L, balAfterUpdate, "编辑后余额应只扣减一次新金额");
    }

    @Test @Order(4)
    void archiveAndGuardedDelete() {
        Long catId = categoryId;
        // 有账单引用的分类不可删
        assertThrows(BizException.class, () -> categoryService.deleteCategory(catId));
        // 归档后可隐藏
        var upd = new com.family.ledger.api.ledger.CategoryUpdateRequest();
        upd.setArchived(true);
        categoryService.updateCategory(catId, upd);
        assertTrue(categoryService.listCategories("EXPENSE", true).stream()
                .anyMatch(c -> c.getId().equals(catId) && c.getArchived() != null && c.getArchived() == 1));
        // 恢复
        upd.setArchived(false);
        categoryService.updateCategory(catId, upd);
    }

    @Test @Order(5)
    void aaSettlementFlow() {
        // owner 垫付 28 元，owner + member 两人分摊（预算内）
        TransactionCreateRequest tx = new TransactionCreateRequest();
        tx.setAmountCent(2800L); tx.setAccountId(accountId); tx.setCategoryId(categoryId);
        tx.setType("EXPENSE");
        tx.setShareUserIds(List.of(ownerId, memberId));
        Long txId = transactionService.create(tx);

        SettlementSummaryVO summary = aaService.summary();
        // member 应付 owner 1400 分
        assertTrue(summary.getPlans().stream().anyMatch(p ->
                p.getFromUserId().equals(memberId) && p.getToUserId().equals(ownerId)
                        && p.getAmountCent() == 1400L), "应生成成员向户主转 14 元的方案");

        SettlementCreateRequest settle = new SettlementCreateRequest();
        settle.setFromUserId(memberId); settle.setToUserId(ownerId); settle.setAmountCent(1400L);
        aaService.settle(settle);
        SettlementSummaryVO after = aaService.summary();
        assertTrue(after.getPlans().isEmpty(), "结算后应无待还方案");
    }

    @Test @Order(6)
    void reconcileBalances() {
        List<AccountReconcileVO> list = reportService.reconcile();
        assertFalse(list.isEmpty());
        assertTrue(list.stream().anyMatch(a -> a.getAccountId().equals(accountId)));
        AccountReconcileVO target = list.stream().filter(a -> a.getAccountId().equals(accountId))
                .findFirst().orElseThrow();
        assertEquals(0L, target.getDiffCent(), "账户余额应等于流水重放值");
    }

    @Test @Order(7)
    void familyRolesAndSwitch() {
        // 任命成员为管理员
        familyService.updateRole(ownerId, memberId, "ADMIN");
        // 多家庭列表：成员应在列表中
        List<FamilySummaryVO> families = familyService.listMyFamilies(memberId);
        assertTrue(families.stream().anyMatch(f -> f.getId().equals(familyId)));
        // 成员不能任命角色（非户主）
        TenantContext.set(familyId, memberId, "ADMIN");
        assertThrows(BizException.class, () -> familyService.updateRole(memberId, ownerId, "MEMBER"));
        TenantContext.set(familyId, ownerId, "OWNER");
    }

    @AfterAll
    static void cleanup() {
        TenantContext.clear();
    }
}
