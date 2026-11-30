package com.family.ledger.app.recurring;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.family.ledger.api.recurring.RecurringRuleRequest;
import com.family.ledger.api.recurring.RecurringRuleVO;
import com.family.ledger.app.ledger.entity.Account;
import com.family.ledger.app.ledger.entity.Category;
import com.family.ledger.app.ledger.mapper.AccountMapper;
import com.family.ledger.app.ledger.mapper.CategoryMapper;
import com.family.ledger.app.recurring.entity.RecurringRule;
import com.family.ledger.app.recurring.mapper.RecurringRuleMapper;
import com.family.ledger.app.transaction.entity.TransactionRecord;
import com.family.ledger.app.transaction.mapper.TransactionMapper;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import com.family.ledger.common.TenantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 周期记账规则：CRUD + 每月自动生成账单 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecurringService {

    private final RecurringRuleMapper ruleMapper;
    private final AccountMapper accountMapper;
    private final CategoryMapper categoryMapper;
    private final TransactionMapper transactionMapper;

    public List<RecurringRuleVO> list() {
        Long familyId = AccessGuard.requireFamily();
        List<RecurringRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<RecurringRule>()
                .eq(RecurringRule::getFamilyId, familyId)
                .orderByAsc(RecurringRule::getDayOfMonth));
        Map<Long, String> accNames = accountMapper.selectList(null).stream()
                .collect(Collectors.toMap(Account::getId, Account::getName, (a, b) -> a));
        Map<Long, String> catNames = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName, (a, b) -> a));
        return rules.stream().map(r -> new RecurringRuleVO(
                String.valueOf(r.getId()), r.getName(), r.getAmountCent(), r.getType(),
                String.valueOf(r.getAccountId()), accNames.get(r.getAccountId()),
                r.getCategoryId() == null ? null : String.valueOf(r.getCategoryId()),
                r.getCategoryId() == null ? null : catNames.get(r.getCategoryId()),
                r.getDayOfMonth(), r.getRemark(),
                r.getEnabled() != null && r.getEnabled() == 1,
                r.getLastRunMonth(), r.getCreatedAt())).toList();
    }

    @Transactional
    public void create(RecurringRuleRequest req) {
        Long familyId = AccessGuard.requireFamily();
        validate(req, familyId);
        RecurringRule rule = new RecurringRule();
        rule.setId(IdWorker.getId());
        rule.setFamilyId(familyId);
        rule.setName(req.getName().trim());
        rule.setAmountCent(req.getAmountCent());
        rule.setType(normalizeType(req.getType()));
        rule.setAccountId(req.getAccountId());
        rule.setCategoryId(req.getCategoryId());
        rule.setMemberId(TenantContext.getUserId());
        rule.setDayOfMonth(req.getDayOfMonth() == null ? 1 : req.getDayOfMonth());
        rule.setRemark(req.getRemark());
        rule.setEnabled(req.getEnabled() == null || req.getEnabled() == 1 ? 1 : 0);
        rule.setCreatedAt(LocalDateTime.now());
        rule.setUpdatedAt(LocalDateTime.now());
        rule.setDeleted(0);
        ruleMapper.insert(rule);
    }

    @Transactional
    public void update(String id, RecurringRuleRequest req) {
        AccessGuard.requireFamily();
        Long familyId = TenantContext.getFamilyId();
        RecurringRule rule = ruleMapper.selectById(id);
        if (rule == null || !familyId.equals(rule.getFamilyId())) {
            throw new BizException(ResultCode.NOT_FOUND);
        }
        validate(req, familyId);
        rule.setName(req.getName().trim());
        rule.setAmountCent(req.getAmountCent());
        rule.setType(normalizeType(req.getType()));
        rule.setAccountId(req.getAccountId());
        rule.setCategoryId(req.getCategoryId());
        rule.setDayOfMonth(req.getDayOfMonth() == null ? 1 : req.getDayOfMonth());
        rule.setRemark(req.getRemark());
        rule.setEnabled(req.getEnabled() == null || req.getEnabled() == 1 ? 1 : 0);
        rule.setUpdatedAt(LocalDateTime.now());
        ruleMapper.updateById(rule);
    }

    @Transactional
    public void toggle(String id) {
        Long familyId = AccessGuard.requireFamily();
        RecurringRule rule = ruleMapper.selectById(id);
        if (rule == null || !familyId.equals(rule.getFamilyId())) {
            throw new BizException(ResultCode.NOT_FOUND);
        }
        rule.setEnabled(rule.getEnabled() != null && rule.getEnabled() == 1 ? 0 : 1);
        rule.setUpdatedAt(LocalDateTime.now());
        ruleMapper.updateById(rule);
    }

    @Transactional
    public void delete(String id) {
        Long familyId = AccessGuard.requireFamily();
        RecurringRule rule = ruleMapper.selectById(id);
        if (rule == null || !familyId.equals(rule.getFamilyId())) {
            throw new BizException(ResultCode.NOT_FOUND);
        }
        ruleMapper.deleteById(id);
    }

    /** 手动触发生成（也供定时任务复用） */
    @Transactional(rollbackFor = Exception.class)
    public int generateForMonth(String month) {
        List<RecurringRule> rules = ruleMapper.findPending(month);
        int generated = 0;
        YearMonth ym = YearMonth.parse(month);
        Long prevFamily = TenantContext.getFamilyId();
        Long prevUser = TenantContext.getUserId();
        String prevRole = TenantContext.getRole();
        try {
        for (RecurringRule rule : rules) {
            // 定时任务无请求上下文，必须为每个规则切换租户，否则租户插件查不到数据
            TenantContext.set(rule.getFamilyId(), rule.getMemberId(), "SYSTEM");
            int day = Math.min(rule.getDayOfMonth() == null ? 1 : rule.getDayOfMonth(), ym.lengthOfMonth());
            LocalDate date = ym.atDay(day);
            try {
                generateOne(rule, date);
                rule.setLastRunMonth(month);
                rule.setUpdatedAt(LocalDateTime.now());
                ruleMapper.updateById(rule);
                generated++;
            } catch (Exception e) {
                log.warn("周期记账生成失败 ruleId={} name={}: {}", rule.getId(), rule.getName(), e.getMessage());
            }
        }
        } finally {
            if (prevFamily == null) TenantContext.clear();
            else TenantContext.set(prevFamily, prevUser, prevRole);
        }
        return generated;
    }

    private void generateOne(RecurringRule rule, LocalDate date) {
        // 幂等：同规则同日期只生成一次
        Long exists = transactionMapper.selectCount(new LambdaQueryWrapper<TransactionRecord>()
                .eq(TransactionRecord::getFamilyId, rule.getFamilyId())
                .eq(TransactionRecord::getOccurredDate, date)
                .eq(TransactionRecord::getAmountCent, rule.getAmountCent())
                .likeRight(TransactionRecord::getRemark, rule.getName()));
        if (exists != null && exists > 0) return;

        TransactionRecord tx = new TransactionRecord();
        tx.setId(IdWorker.getId());
        tx.setFamilyId(rule.getFamilyId());
        tx.setAmountCent(rule.getAmountCent());
        tx.setType(rule.getType());
        tx.setAccountId(rule.getAccountId());
        tx.setCategoryId(rule.getCategoryId());
        tx.setMemberId(rule.getMemberId());
        tx.setOccurredDate(date);
        tx.setRemark(rule.getName() + (rule.getRemark() == null ? "" : " - " + rule.getRemark()));
        tx.setSource("RULE");
        tx.setCurrency("CNY");
        tx.setCreatedAt(LocalDateTime.now());
        tx.setUpdatedAt(LocalDateTime.now());
        tx.setDeleted(0);
        transactionMapper.insert(tx);

        boolean expense = "EXPENSE".equals(rule.getType());
        Account account = accountMapper.selectById(rule.getAccountId());
        boolean creditCard = account != null && "CREDIT".equalsIgnoreCase(account.getType());
        // 支出扣减（信用卡增加欠款），收入增加
        long delta = expense ? -rule.getAmountCent() : rule.getAmountCent();
        if (expense && !creditCard) {
            int rows = accountMapper.adjustBalance(rule.getAccountId(), delta, 0);
            if (rows == 0) throw new BizException(ResultCode.INSUFFICIENT_BALANCE);
        } else {
            accountMapper.adjustBalance(rule.getAccountId(), delta, 1);
        }
    }

    private void validate(RecurringRuleRequest req, Long familyId) {
        if (req.getAmountCent() == null || req.getAmountCent() <= 0) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "金额必须大于 0");
        }
        Account acc = accountMapper.selectById(req.getAccountId());
        if (acc == null || !familyId.equals(acc.getFamilyId())) {
            throw new BizException(ResultCode.ACCOUNT_NOT_FOUND);
        }
        if (req.getDayOfMonth() != null && (req.getDayOfMonth() < 1 || req.getDayOfMonth() > 28)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "生成日期需在 1-28 之间");
        }
    }

    private static String normalizeType(String type) {
        String t = type == null ? "EXPENSE" : type.trim().toUpperCase();
        if (!List.of("EXPENSE", "INCOME").contains(t)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "周期类型仅支持 EXPENSE / INCOME");
        }
        return t;
    }
}
