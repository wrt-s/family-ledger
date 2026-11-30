package com.family.ledger.app.transaction;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.family.ledger.api.transaction.TransactionCreateRequest;
import com.family.ledger.api.transaction.TransactionQuery;
import com.family.ledger.api.transaction.TransactionVO;
import com.family.ledger.app.aa.AAService;
import com.family.ledger.app.budget.BudgetGuard;
import com.family.ledger.app.family.entity.FamilyMember;
import com.family.ledger.app.family.mapper.FamilyMemberMapper;
import com.family.ledger.app.ledger.entity.Account;
import com.family.ledger.app.ledger.entity.Category;
import com.family.ledger.app.ledger.mapper.AccountMapper;
import com.family.ledger.app.ledger.mapper.CategoryMapper;
import com.family.ledger.app.transaction.entity.TransactionRecord;
import com.family.ledger.app.transaction.mapper.TransactionMapper;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import com.family.ledger.common.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 记账服务：记一笔 / 流水查询。
 * 事务边界：账单写入 + 账户余额变动必须原子完成，否则会出现账实不符。
 */
@Service
@RequiredArgsConstructor
public class TransactionService {

    private static final Set<String> ALLOWED_TYPES = Set.of("EXPENSE", "INCOME", "TRANSFER", "OPENING");

    private final TransactionMapper transactionMapper;
    private final AccountMapper accountMapper;
    private final CategoryMapper categoryMapper;
    private final FamilyMemberMapper memberMapper;
    private final BudgetGuard budgetGuard;
    private final AAService aaService;
    private final com.family.ledger.app.budget.mapper.BudgetMapper budgetMapper;
    private final com.family.ledger.app.notification.NotificationService notificationService;

    @Transactional(rollbackFor = Exception.class)
    public Long create(TransactionCreateRequest req) {
        Long familyId = AccessGuard.requireFamily();
        Prepared p = prepare(req);

        // 支出落库前做预算硬拦截（可通过 app.budget.block-exceeded=false 关闭）
        if ("EXPENSE".equals(p.type)) {
            budgetGuard.checkExpense(p.date, p.categoryId, p.amount, null);
        }

        TransactionRecord record = new TransactionRecord();
        record.setFamilyId(familyId);
        record.setAmountCent(p.amount);
        record.setType(p.type);
        record.setAccountId(p.account.getId());
        record.setToAccountId(p.toAccountId);
        record.setCategoryId(p.categoryId);
        // 存 userId（与报表/成员昵称映射一致），不是 family_member 主键
        record.setMemberId(TenantContext.getUserId());
        record.setOccurredDate(p.date);
        record.setRemark(req.getRemark());
        record.setSource("MANUAL");
        record.setCurrency(p.currency());
        record.setOriginalAmountCent(p.originalAmountCent());
        record.setExchangeRate(p.exchangeRate());
        record.setDeleted(0);
        transactionMapper.insert(record);
        if ("EXPENSE".equals(p.type) && req.getShareUserIds() != null && !req.getShareUserIds().isEmpty()) {
            aaService.createShares(record.getId(), p.amount, TenantContext.getUserId(), req.getShareUserIds());
        }

        applyBalance(p);
        if ("EXPENSE".equals(p.type)) {
            notifyBudgetThreshold(p.date, familyId);
        }
        return record.getId();
    }

    /** 支出落库后：若月总预算进度跨过提醒阈值，通知管理员（每月份只提醒一次） */
    private void notifyBudgetThreshold(LocalDate date, Long familyId) {
        try {
            String month = java.time.YearMonth.from(date).toString();
            com.family.ledger.app.budget.entity.Budget total = budgetMapper.selectOne(
                    new LambdaQueryWrapper<com.family.ledger.app.budget.entity.Budget>()
                            .eq(com.family.ledger.app.budget.entity.Budget::getMonth, month)
                            .eq(com.family.ledger.app.budget.entity.Budget::getCategoryId, 0L));
            if (total == null || total.getLimitCent() == null || total.getLimitCent() <= 0) return;
            Long spent = transactionMapper.selectList(new LambdaQueryWrapper<TransactionRecord>()
                            .eq(TransactionRecord::getType, "EXPENSE")
                            .likeRight(TransactionRecord::getOccurredDate, month))
                    .stream().mapToLong(TransactionRecord::getAmountCent).sum();
            int pct = (int) Math.round(spent * 100.0 / total.getLimitCent());
            int threshold = total.getAlertPercent() == null ? 80 : total.getAlertPercent();
            if (pct >= threshold && pct < 100) {
                String alertKey = month + " 月度预算已使用";
                Long exists = notificationService.countByContentLike(familyId, alertKey);
                if (exists != null && exists > 0) return;
                notificationService.notifyManagers(familyId, "BUDGET",
                        "预算使用提醒",
                        month + " 月度预算已使用 " + pct + "%，请留意支出",
                        "budgets");
            }
        } catch (Exception e) {
            // 通知失败不影响记账
        }
    }

    /** 编辑账单：先回滚旧账余额，再落新数据并应用新余额；全程事务保证账实一致。 */
    @Transactional(rollbackFor = Exception.class)
    public Long update(Long id, TransactionCreateRequest req) {
        AccessGuard.requireFamily();
        TransactionRecord old = transactionMapper.lockById(id);
        if (old == null) {
            throw new BizException(ResultCode.TRANSACTION_NOT_FOUND);
        }
        Long uid = TenantContext.getUserId();
        boolean own = uid != null && uid.equals(old.getMemberId());
        if (!own && !AccessGuard.isManager()) {
            throw new BizException(ResultCode.FORBIDDEN);
        }
        if ("OPENING".equals(old.getType())) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "期初余额流水不可编辑");
        }

        Prepared p = prepare(req);
        if ("EXPENSE".equals(p.type)) {
            budgetGuard.checkExpense(p.date, p.categoryId, p.amount, id);
        }

        // 回滚旧账余额
        rollbackBalance(old);

        old.setAmountCent(p.amount);
        old.setType(p.type);
        old.setAccountId(p.account.getId());
        old.setToAccountId(p.toAccountId);
        old.setCategoryId(p.categoryId);
        old.setOccurredDate(p.date);
        old.setRemark(req.getRemark());
        old.setCurrency(p.currency());
        old.setOriginalAmountCent(p.originalAmountCent());
        old.setExchangeRate(p.exchangeRate());
        transactionMapper.updateById(old);
        if ("EXPENSE".equals(p.type)) {
            // 编辑时只要传了 shareUserIds 就重建；传空列表表示取消分摊
            aaService.replaceShares(old.getId(), p.amount,
                    old.getMemberId() == null ? TenantContext.getUserId() : old.getMemberId(),
                    req.getShareUserIds());
        }

        applyBalance(p);
        return old.getId();
    }

    /** 校验并归一化入参，产出可直接落库的字段集合，供 create/update 共用 */
    private Prepared prepare(TransactionCreateRequest req) {
        String type = normalizeType(req.getType());
        if ("OPENING".equals(type)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "期初余额仅能在新建账户时写入");
        }
        LocalDate date = req.getOccurredDate() == null ? LocalDate.now() : req.getOccurredDate();
        long amount = resolveAmountCent(req);

        Account account = accountMapper.selectById(req.getAccountId());
        if (account == null) {
            throw new BizException(ResultCode.ACCOUNT_NOT_FOUND);
        }

        Long categoryId = req.getCategoryId();
        if ("TRANSFER".equals(type)) {
            categoryId = null;
        } else {
            if (categoryId == null) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "请选择分类");
            }
            Category category = categoryMapper.selectById(categoryId);
            if (category == null) {
                throw new BizException(ResultCode.CATEGORY_NOT_FOUND);
            }
            if (category.getType() != null && !category.getType().equals(type)) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "分类类型与账单类型不一致");
            }
        }

        Long toAccountId = null;
        if ("TRANSFER".equals(type)) {
            if (req.getToAccountId() == null) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "转账必须指定目标账户");
            }
            if (req.getToAccountId().equals(req.getAccountId())) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "转出与转入账户不能相同");
            }
            Account to = accountMapper.selectById(req.getToAccountId());
            if (to == null) {
                throw new BizException(ResultCode.ACCOUNT_NOT_FOUND);
            }
            toAccountId = to.getId();
        }
        String currency = req.getCurrency();
        boolean multi = currency != null && !currency.isBlank() && !"CNY".equalsIgnoreCase(currency);
        return new Prepared(type, date, amount, account, categoryId, toAccountId,
                multi ? currency.toUpperCase() : null,
                multi ? req.getOriginalAmountCent() : null,
                multi ? req.getExchangeRate() : null);
    }

    /** 按账单类型应用余额变动 */
    private void applyBalance(Prepared p) {
        if ("EXPENSE".equals(p.type)) {
            debit(p.account, p.amount);
        } else if ("INCOME".equals(p.type)) {
            credit(p.account.getId(), p.amount);
        } else if ("TRANSFER".equals(p.type)) {
            debit(p.account, p.amount);
            credit(p.toAccountId, p.amount);
        }
    }

    /** 回滚一条既有账单造成的余额变动（允许暂时为负，优先保证账实一致） */
    private void rollbackBalance(TransactionRecord record) {
        String type = record.getType();
        if (!ALLOWED_TYPES.contains(type)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "无法回滚未知类型账单: " + type);
        }
        long amount = record.getAmountCent();
        if ("EXPENSE".equals(type)) {
            if (record.getAccountId() != null) forceAdjust(record.getAccountId(), amount);
        } else if ("INCOME".equals(type) || "OPENING".equals(type)) {
            if (record.getAccountId() != null) forceAdjust(record.getAccountId(), -amount);
        } else if ("TRANSFER".equals(type)) {
            if (record.getAccountId() != null) forceAdjust(record.getAccountId(), amount);
            if (record.getToAccountId() != null) forceAdjust(record.getToAccountId(), -amount);
        }
    }

    /**
     * 多币种折算：amountCent 恒为折算后的人民币分。
     * - 未传 currency 或为 CNY：直接用前端传入的 amountCent（兼容旧客户端）
     * - 传了其他币种：校验原币金额与汇率，按 原币最小单位 × 汇率 四舍五入得人民币分
     */
    private long resolveAmountCent(TransactionCreateRequest req) {
        String currency = req.getCurrency();
        if (currency == null || currency.isBlank() || "CNY".equalsIgnoreCase(currency)) {
            if (req.getAmountCent() == null) {
                throw new BizException(ResultCode.PARAM_ERROR.getCode(), "金额不能为空");
            }
            return req.getAmountCent();
        }
        if (req.getOriginalAmountCent() == null || req.getExchangeRate() == null
                || req.getExchangeRate().signum() <= 0) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "多币种记账需提供原币金额与有效汇率");
        }
        return Math.round(req.getOriginalAmountCent() * req.getExchangeRate().doubleValue());
    }

    private record Prepared(String type, LocalDate date, long amount, Account account,
                            Long categoryId, Long toAccountId,
                            String currency, Long originalAmountCent, java.math.BigDecimal exchangeRate) {}

    /**
     * 新建账户时写入期初余额流水，保证余额可由流水重放。
     * 调用方须已插入账户且当前余额为 0。
     */
    @Transactional(rollbackFor = Exception.class)
    public void postOpening(Long accountId, long amountCent, LocalDate occurredDate) {
        if (amountCent == 0) {
            return;
        }
        Long familyId = AccessGuard.requireFamily();
        Account account = accountMapper.selectById(accountId);
        if (account == null) {
            throw new BizException(ResultCode.ACCOUNT_NOT_FOUND);
        }
        TransactionRecord record = new TransactionRecord();
        record.setFamilyId(familyId);
        record.setAmountCent(Math.abs(amountCent));
        record.setType("OPENING");
        record.setAccountId(accountId);
        record.setToAccountId(null);
        record.setCategoryId(null);
        record.setMemberId(TenantContext.getUserId());
        record.setOccurredDate(occurredDate == null ? LocalDate.now() : occurredDate);
        record.setRemark("期初余额");
        record.setSource("SYSTEM");
        record.setDeleted(0);
        transactionMapper.insert(record);
        if (amountCent > 0) {
            credit(accountId, amountCent);
        } else {
            debit(account, Math.abs(amountCent));
        }
    }

    private static String normalizeType(String type) {
        String t = type == null || type.isBlank() ? "EXPENSE" : type.trim().toUpperCase();
        if (!ALLOWED_TYPES.contains(t)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(),
                    "账单类型仅支持 EXPENSE / INCOME / TRANSFER");
        }
        return t;
    }

    /**
     * 删除账单：锁行 + 权限校验 + 回滚余额。
     * 普通成员只能删自己的；户主/管理员可删任意账单。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        AccessGuard.requireFamily();
        TransactionRecord record = transactionMapper.lockById(id);
        if (record == null) {
            throw new BizException(ResultCode.TRANSACTION_NOT_FOUND);
        }
        Long uid = TenantContext.getUserId();
        boolean own = uid != null && uid.equals(record.getMemberId());
        if (!own && !AccessGuard.isManager()) {
            throw new BizException(ResultCode.FORBIDDEN);
        }
        // 回滚允许余额暂时为负，优先保证账实一致
        rollbackBalance(record);
        aaService.replaceShares(id, 0, TenantContext.getUserId(), null);
        transactionMapper.deleteById(id);
    }

    private void debit(Account account, long amount) {
        boolean creditCard = "CREDIT".equalsIgnoreCase(account.getType());
        int rows = accountMapper.adjustBalance(account.getId(), -amount, creditCard ? 1 : 0);
        if (rows == 0) {
            if (accountMapper.selectById(account.getId()) == null) {
                throw new BizException(ResultCode.ACCOUNT_NOT_FOUND);
            }
            throw new BizException(ResultCode.INSUFFICIENT_BALANCE);
        }
    }

    private void credit(Long accountId, long amount) {
        forceAdjust(accountId, amount);
    }

    private void forceAdjust(Long accountId, long delta) {
        int rows = accountMapper.adjustBalance(accountId, delta, 1);
        if (rows == 0) {
            throw new BizException(ResultCode.ACCOUNT_NOT_FOUND);
        }
    }

    /** 流水查询：分页 + 多条件，租户插件自动加 family_id */
    public IPage<TransactionVO> query(TransactionQuery q) {
        AccessGuard.requireFamily();
        if ((q.getMonth() == null || q.getMonth().isBlank())
                && q.getFrom() == null && q.getTo() == null) {
            q.setMonth(java.time.YearMonth.now().toString());
        }
        Page<TransactionRecord> page = new Page<>(q.getPage(), q.getSize());
        LambdaQueryWrapper<TransactionRecord> w = new LambdaQueryWrapper<>();
        if (q.getMonth() != null && !q.getMonth().isBlank()) {
            w.likeRight(TransactionRecord::getOccurredDate, q.getMonth());
        }
        w.ge(q.getFrom() != null, TransactionRecord::getOccurredDate, q.getFrom());
        w.le(q.getTo() != null, TransactionRecord::getOccurredDate, q.getTo());
        if (q.getAccountId() != null) {
            Long accountId = q.getAccountId();
            w.and(wrapper -> wrapper
                    .eq(TransactionRecord::getAccountId, accountId)
                    .or(or -> or.eq(TransactionRecord::getType, "TRANSFER")
                            .eq(TransactionRecord::getToAccountId, accountId)));
        }
        w.eq(q.getCategoryId() != null, TransactionRecord::getCategoryId, q.getCategoryId());
        w.eq(q.getMemberId() != null, TransactionRecord::getMemberId, q.getMemberId());
        w.eq(q.getType() != null, TransactionRecord::getType, q.getType());
        // 关键词搜索：备注模糊匹配，或分类名匹配（先查分类 ID）
        if (q.getKeyword() != null && !q.getKeyword().isBlank()) {
            String kw = q.getKeyword().trim();
            List<Long> matchedCatIds = categoryMapper.selectList(
                    new LambdaQueryWrapper<Category>().like(Category::getName, kw))
                    .stream().map(Category::getId).toList();
            w.and(wrapper -> wrapper
                    .like(TransactionRecord::getRemark, kw)
                    .or(!matchedCatIds.isEmpty(), or -> or.in(TransactionRecord::getCategoryId, matchedCatIds)));
        }
        w.ne(TransactionRecord::getType, "OPENING");
        w.orderByDesc(TransactionRecord::getOccurredDate);

        IPage<TransactionRecord> raw = transactionMapper.selectPage(page, w);
        Map<Long, String> memberNames = memberMapper.selectList(null).stream()
                .collect(Collectors.toMap(FamilyMember::getUserId, FamilyMember::getNickname, (a, b) -> a));

        Set<Long> accountIds = new HashSet<>();
        Set<Long> categoryIds = new HashSet<>();
        for (TransactionRecord r : raw.getRecords()) {
            if (r.getAccountId() != null) accountIds.add(r.getAccountId());
            if (r.getToAccountId() != null) accountIds.add(r.getToAccountId());
            if (r.getCategoryId() != null) categoryIds.add(r.getCategoryId());
        }
        Map<Long, String> accountNames = accountIds.isEmpty() ? Map.of() :
                accountMapper.selectBatchIds(accountIds).stream()
                        .collect(Collectors.toMap(Account::getId, Account::getName, (a, b) -> a));
        Map<Long, String> categoryNames = categoryIds.isEmpty() ? Map.of() :
                categoryMapper.selectBatchIds(categoryIds).stream()
                        .collect(Collectors.toMap(Category::getId, Category::getName, (a, b) -> a));

        return raw.convert(r -> toVO(r, memberNames, accountNames, categoryNames));
    }

    private TransactionVO toVO(TransactionRecord r, Map<Long, String> memberNames,
                               Map<Long, String> accountNames, Map<Long, String> categoryNames) {
        TransactionVO vo = new TransactionVO();
        vo.setId(r.getId());
        vo.setAmountCent(r.getAmountCent());
        vo.setType(r.getType());
        vo.setAccountId(r.getAccountId());
        vo.setToAccountId(r.getToAccountId());
        vo.setCategoryId(r.getCategoryId());
        vo.setMemberId(r.getMemberId());
        vo.setOccurredDate(r.getOccurredDate());
        vo.setRemark(r.getRemark());
        vo.setCreatedAt(r.getCreatedAt());
        vo.setMemberName(memberNames.get(r.getMemberId()));
        vo.setAccountName(accountNames.get(r.getAccountId()));
        vo.setToAccountName(accountNames.get(r.getToAccountId()));
        vo.setCategoryName(categoryNames.get(r.getCategoryId()));
        vo.setCurrency(r.getCurrency());
        vo.setOriginalAmountCent(r.getOriginalAmountCent());
        vo.setExchangeRate(r.getExchangeRate());
        return vo;
    }
}
