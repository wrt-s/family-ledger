package com.family.ledger.app.backup;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.family.ledger.api.backup.BackupData;
import com.family.ledger.app.aa.entity.Settlement;
import com.family.ledger.app.aa.entity.TxShare;
import com.family.ledger.app.aa.mapper.SettlementMapper;
import com.family.ledger.app.aa.mapper.TxShareMapper;
import com.family.ledger.app.budget.entity.Budget;
import com.family.ledger.app.budget.mapper.BudgetMapper;
import com.family.ledger.app.family.entity.Family;
import com.family.ledger.app.family.entity.FamilyMember;
import com.family.ledger.app.family.mapper.FamilyMapper;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 家庭账本备份与恢复。
 *
 * 导出：把当前家庭的全部业务数据序列化成 BackupData（不含用户/密码/secrets）。
 * 导入：合并模式——账户/分类按名称匹配复用，账单按「原ID」去重，
 *       避免重复导入产生重复数据，也不会覆盖现有数据。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BackupService {

    private final AccountMapper accountMapper;
    private final CategoryMapper categoryMapper;
    private final TransactionMapper transactionMapper;
    private final BudgetMapper budgetMapper;
    private final TxShareMapper shareMapper;
    private final SettlementMapper settlementMapper;
    private final FamilyMapper familyMapper;
    private final FamilyMemberMapper memberMapper;

    /** 导出当前家庭的完整备份 */
    public BackupData exportData() {
        Long familyId = AccessGuard.requireFamily();
        BackupData data = new BackupData();
        data.setExportedAt(LocalDateTime.now().toString());

        Family family = familyMapper.selectById(familyId);
        data.setFamilyName(family == null ? null : family.getName());

        List<Account> accounts = accountMapper.selectList(new LambdaQueryWrapper<Account>()
                .eq(Account::getFamilyId, familyId));
        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getFamilyId, familyId));
        List<TransactionRecord> txs = transactionMapper.selectList(new LambdaQueryWrapper<TransactionRecord>()
                .eq(TransactionRecord::getFamilyId, familyId));
        List<Budget> budgets = budgetMapper.selectList(new LambdaQueryWrapper<Budget>()
                .eq(Budget::getFamilyId, familyId));
        List<TxShare> shares = shareMapper.selectList(new LambdaQueryWrapper<TxShare>()
                .eq(TxShare::getFamilyId, familyId));
        List<Settlement> settlements = settlementMapper.selectList(new LambdaQueryWrapper<Settlement>()
                .eq(Settlement::getFamilyId, familyId));

        Map<Long, String> accNames = accounts.stream()
                .collect(Collectors.toMap(Account::getId, Account::getName, (a, b) -> a));
        Map<Long, String> catNames = categories.stream()
                .collect(Collectors.toMap(Category::getId, Category::getName, (a, b) -> a));
        Map<Long, String> nicknames = memberMapper.selectList(new LambdaQueryWrapper<FamilyMember>()
                        .eq(FamilyMember::getFamilyId, familyId))
                .stream().collect(Collectors.toMap(FamilyMember::getUserId,
                        m -> m.getNickname() == null ? "成员" : m.getNickname(), (a, b) -> a));
        Map<Long, String> txRemarks = txs.stream()
                .collect(Collectors.toMap(TransactionRecord::getId,
                        t -> t.getRemark() == null ? "" : t.getRemark(), (a, b) -> a));

        for (Account a : accounts) {
            BackupData.Account vo = new BackupData.Account();
            vo.setName(a.getName());
            vo.setType(a.getType());
            vo.setBalanceCent(a.getBalanceCent());
            vo.setIcon(a.getIcon());
            vo.setSortOrder(a.getSortOrder());
            vo.setArchived(a.getArchived() != null && a.getArchived() == 1);
            data.getAccounts().add(vo);
        }
        for (Category c : categories) {
            BackupData.Category vo = new BackupData.Category();
            vo.setName(c.getName());
            vo.setType(c.getType());
            vo.setIcon(c.getIcon());
            vo.setSortOrder(c.getSortOrder());
            vo.setBuiltIn(c.getBuiltIn() != null && c.getBuiltIn() == 1);
            vo.setArchived(c.getArchived() != null && c.getArchived() == 1);
            data.getCategories().add(vo);
        }
        for (TransactionRecord t : txs) {
            BackupData.Transaction vo = new BackupData.Transaction();
            vo.setOriginalId(t.getId());
            vo.setAmountCent(t.getAmountCent());
            vo.setType(t.getType());
            vo.setAccountName(accNames.get(t.getAccountId()));
            vo.setToAccountName(accNames.get(t.getToAccountId()));
            vo.setCategoryName(catNames.get(t.getCategoryId()));
            vo.setMemberNickname(nicknames.get(t.getMemberId()));
            vo.setOccurredDate(t.getOccurredDate() == null ? null : t.getOccurredDate().toString());
            vo.setRemark(t.getRemark());
            vo.setSource(t.getSource());
            vo.setCurrency(t.getCurrency());
            vo.setOriginalAmountCent(t.getOriginalAmountCent());
            vo.setExchangeRate(t.getExchangeRate());
            data.getTransactions().add(vo);
        }
        for (Budget b : budgets) {
            BackupData.Budget vo = new BackupData.Budget();
            vo.setMonth(b.getMonth());
            vo.setCategoryName(b.getCategoryId() == null || b.getCategoryId() == 0
                    ? null : catNames.get(b.getCategoryId()));
            vo.setLimitCent(b.getLimitCent());
            vo.setAlertPercent(b.getAlertPercent());
            data.getBudgets().add(vo);
        }
        for (TxShare s : shares) {
            BackupData.Share vo = new BackupData.Share();
            vo.setMemberNickname(nicknames.get(s.getUserId()));
            vo.setTxRemark(txRemarks.get(s.getTxId()));
            TransactionRecord tx = txs.stream().filter(t -> t.getId().equals(s.getTxId())).findFirst().orElse(null);
            vo.setOccurredDate(tx == null || tx.getOccurredDate() == null ? null : tx.getOccurredDate().toString());
            vo.setShareCent(s.getShareCent());
            vo.setSettled(s.getSettled() != null && s.getSettled() == 1);
            data.getShares().add(vo);
        }
        for (Settlement s : settlements) {
            BackupData.Settlement vo = new BackupData.Settlement();
            vo.setFromNickname(nicknames.get(s.getFromUserId()));
            vo.setToNickname(nicknames.get(s.getToUserId()));
            vo.setAmountCent(s.getAmountCent());
            vo.setRemark(s.getRemark());
            vo.setOccurredDate(s.getOccurredDate() == null ? null : s.getOccurredDate().toString());
            data.getSettlements().add(vo);
        }
        return data;
    }

    /** 合并导入：返回导入统计 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Integer> importData(BackupData data) {
        AccessGuard.requireFamily();
        if (data == null || data.getAccounts() == null || data.getCategories() == null
                || data.getTransactions() == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "备份文件格式不正确");
        }
        Long familyId = TenantContext.getFamilyId();
        Long operatorId = TenantContext.getUserId();

        // 现有成员：昵称 -> userId（用于还原记账人）
        Map<String, Long> members = memberMapper.selectList(new LambdaQueryWrapper<FamilyMember>()
                        .eq(FamilyMember::getFamilyId, familyId))
                .stream().collect(Collectors.toMap(
                        m -> m.getNickname() == null ? "成员" : m.getNickname(),
                        FamilyMember::getUserId, (a, b) -> a));
        Long fallbackUser = members.values().stream().findFirst().orElse(operatorId);

        // 账户：按名称匹配复用，不存在则新建
        List<Account> existAccounts = accountMapper.selectList(new LambdaQueryWrapper<Account>()
                .eq(Account::getFamilyId, familyId));
        Map<String, Long> accByName = existAccounts.stream()
                .collect(Collectors.toMap(Account::getName, Account::getId, (a, b) -> a));
        int newAccounts = 0;
        for (BackupData.Account a : data.getAccounts()) {
            if (a.getName() == null || a.getName().isBlank()) continue;
            if (accByName.containsKey(a.getName())) continue;
            Account entity = new Account();
            entity.setId(IdWorker.getId());
            entity.setFamilyId(familyId);
            entity.setName(a.getName().trim());
            entity.setType(a.getType() == null ? "CASH" : a.getType());
            entity.setBalanceCent(a.getBalanceCent() == null ? 0L : a.getBalanceCent());
            entity.setIcon(a.getIcon());
            entity.setSortOrder(a.getSortOrder() == null ? 0 : a.getSortOrder());
            entity.setArchived(Boolean.TRUE.equals(a.getArchived()) ? 1 : 0);
            entity.setCreatedAt(LocalDateTime.now());
            entity.setUpdatedAt(LocalDateTime.now());
            entity.setDeleted(0);
            accountMapper.insert(entity);
            accByName.put(entity.getName(), entity.getId());
            newAccounts++;
        }

        // 分类：按「名称+类型」匹配复用
        List<Category> existCats = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getFamilyId, familyId));
        Map<String, Long> catByKey = existCats.stream()
                .collect(Collectors.toMap(c -> c.getName() + "|" + c.getType(), Category::getId, (a, b) -> a));
        int newCategories = 0;
        for (BackupData.Category c : data.getCategories()) {
            if (c.getName() == null || c.getName().isBlank()) continue;
            String key = c.getName() + "|" + c.getType();
            if (catByKey.containsKey(key)) continue;
            Category entity = new Category();
            entity.setId(IdWorker.getId());
            entity.setFamilyId(familyId);
            entity.setName(c.getName().trim());
            entity.setType(c.getType() == null ? "EXPENSE" : c.getType());
            entity.setIcon(c.getIcon());
            entity.setSortOrder(c.getSortOrder() == null ? 0 : c.getSortOrder());
            entity.setBuiltIn(Boolean.TRUE.equals(c.getBuiltIn()) ? 1 : 0);
            entity.setArchived(Boolean.TRUE.equals(c.getArchived()) ? 1 : 0);
            entity.setCreatedAt(LocalDateTime.now());
            entity.setUpdatedAt(LocalDateTime.now());
            entity.setDeleted(0);
            categoryMapper.insert(entity);
            catByKey.put(key, entity.getId());
            newCategories++;
        }

        // 账单：按原 ID 去重（同一备份重复导入不会产生重复账）
        Set<Long> existingTxIds = transactionMapper.selectList(new LambdaQueryWrapper<TransactionRecord>()
                        .eq(TransactionRecord::getFamilyId, familyId))
                .stream().map(TransactionRecord::getId).collect(Collectors.toSet());
        int newTransactions = 0;
        // 备份的无 ID 账单（老版本）用「日期+金额+备注」做简易去重
        Set<String> existingFingerprints = transactionMapper.selectList(new LambdaQueryWrapper<TransactionRecord>()
                        .eq(TransactionRecord::getFamilyId, familyId))
                .stream().map(t -> fingerprint(t.getOccurredDate(), t.getAmountCent(), t.getRemark()))
                .collect(Collectors.toSet());
        Map<String, Long> txIdByFingerprint = new HashMap<>();
        for (BackupData.Transaction t : data.getTransactions()) {
            if (t.getAmountCent() == null || t.getAmountCent() <= 0) continue;
            if (t.getOriginalId() != null && existingTxIds.contains(t.getOriginalId())) continue;
            String fp = fingerprint(parseDate(t.getOccurredDate()), t.getAmountCent(), t.getRemark());
            if (existingFingerprints.contains(fp)) continue;

            TransactionRecord entity = new TransactionRecord();
            entity.setId(IdWorker.getId());
            entity.setFamilyId(familyId);
            entity.setAmountCent(t.getAmountCent());
            entity.setType(t.getType() == null ? "EXPENSE" : t.getType());
            entity.setAccountId(accByName.getOrDefault(t.getAccountName(),
                    existAccounts.isEmpty() ? null : existAccounts.get(0).getId()));
            entity.setToAccountId(t.getToAccountName() == null ? null : accByName.get(t.getToAccountName()));
            entity.setCategoryId(t.getCategoryName() == null ? null : catByKey.get(t.getCategoryName() + "|" + entity.getType()));
            entity.setMemberId(t.getMemberNickname() == null ? fallbackUser
                    : members.getOrDefault(t.getMemberNickname(), fallbackUser));
            entity.setOccurredDate(parseDate(t.getOccurredDate()));
            entity.setRemark(t.getRemark());
            entity.setSource(t.getSource() == null ? "MANUAL" : t.getSource());
            entity.setCurrency(t.getCurrency());
            entity.setOriginalAmountCent(t.getOriginalAmountCent());
            entity.setExchangeRate(t.getExchangeRate());
            entity.setCreatedAt(LocalDateTime.now());
            entity.setUpdatedAt(LocalDateTime.now());
            entity.setDeleted(0);
            if (entity.getAccountId() == null) continue;
            transactionMapper.insert(entity);
            txIdByFingerprint.put(fp, entity.getId());
            newTransactions++;
        }

        // 预算：按「月份+分类」覆盖式写入
        int newBudgets = 0;
        if (data.getBudgets() != null) {
            for (BackupData.Budget b : data.getBudgets()) {
                if (b.getMonth() == null || b.getLimitCent() == null) continue;
                long catId = b.getCategoryName() == null ? 0L
                        : catByKey.getOrDefault(b.getCategoryName() + "|EXPENSE", 0L);
                Budget exist = budgetMapper.selectOne(new LambdaQueryWrapper<Budget>()
                        .eq(Budget::getMonth, b.getMonth()).eq(Budget::getCategoryId, catId));
                if (exist != null) continue;
                Budget entity = new Budget();
                entity.setId(IdWorker.getId());
                entity.setFamilyId(familyId);
                entity.setMonth(b.getMonth());
                entity.setCategoryId(catId);
                entity.setLimitCent(b.getLimitCent());
                entity.setSpentCent(0L);
                entity.setAlertPercent(b.getAlertPercent() == null ? 80 : b.getAlertPercent());
                entity.setCreatedAt(LocalDateTime.now());
                entity.setUpdatedAt(LocalDateTime.now());
                entity.setDeleted(0);
                budgetMapper.insert(entity);
                newBudgets++;
            }
        }

        // 结算记录
        int newSettlements = 0;
        if (data.getSettlements() != null) {
            for (BackupData.Settlement s : data.getSettlements()) {
                if (s.getAmountCent() == null) continue;
                Settlement entity = new Settlement();
                entity.setId(IdWorker.getId());
                entity.setFamilyId(familyId);
                entity.setFromUserId(members.getOrDefault(s.getFromNickname(), fallbackUser));
                entity.setToUserId(members.getOrDefault(s.getToNickname(), fallbackUser));
                entity.setAmountCent(s.getAmountCent());
                entity.setRemark(s.getRemark());
                entity.setOccurredDate(parseDate(s.getOccurredDate()));
                entity.setCreatedAt(LocalDateTime.now());
                entity.setUpdatedAt(LocalDateTime.now());
                entity.setDeleted(0);
                settlementMapper.insert(entity);
                newSettlements++;
            }
        }

        Map<String, Integer> result = new LinkedHashMap<>();
        result.put("accounts", newAccounts);
        result.put("categories", newCategories);
        result.put("transactions", newTransactions);
        result.put("budgets", newBudgets);
        result.put("settlements", newSettlements);
        log.info("备份导入完成 familyId={} result={}", familyId, result);
        return result;
    }

    private static LocalDate parseDate(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDate.parse(s.length() > 10 ? s.substring(0, 10) : s);
        } catch (Exception e) {
            return null;
        }
    }

    private static String fingerprint(LocalDate date, Long amount, String remark) {
        return (date == null ? "" : date.toString()) + "|" + amount + "|" + (remark == null ? "" : remark.trim());
    }
}
