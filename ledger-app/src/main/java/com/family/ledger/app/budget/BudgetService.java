package com.family.ledger.app.budget;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.family.ledger.api.ledger.BudgetSetRequest;
import com.family.ledger.api.ledger.BudgetVO;
import com.family.ledger.app.budget.entity.Budget;
import com.family.ledger.app.ledger.entity.Category;
import com.family.ledger.app.transaction.entity.TransactionRecord;
import com.family.ledger.app.budget.mapper.BudgetMapper;
import com.family.ledger.app.ledger.mapper.CategoryMapper;
import com.family.ledger.app.transaction.mapper.TransactionMapper;
import com.family.ledger.common.AccessGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 预算服务：设置预算、查看进度与超支状态。
 *
 * spentCent 每次查询时从账单实时聚合。
 * categoryId=0 表示月度总预算（避免 MySQL UNIQUE 对 NULL 不生效导致重复总预算）。
 */
@Service
@RequiredArgsConstructor
public class BudgetService {

    /** 月度总预算的哨兵分类 ID */
    public static final long TOTAL_CATEGORY_ID = 0L;

    private final BudgetMapper budgetMapper;
    private final CategoryMapper categoryMapper;
    private final TransactionMapper transactionMapper;

    @Transactional
    public void set(BudgetSetRequest req) {
        Long familyId = AccessGuard.requireFamily();
        AccessGuard.requireManager();
        long categoryId = normalizeCategoryId(req.getCategoryId());
        LambdaQueryWrapper<Budget> w = new LambdaQueryWrapper<Budget>()
                .eq(Budget::getMonth, req.getMonth())
                .eq(Budget::getCategoryId, categoryId);
        Budget budget = budgetMapper.selectOne(w);
        if (budget == null) {
            budget = new Budget();
            budget.setFamilyId(familyId);
            budget.setMonth(req.getMonth());
            budget.setCategoryId(categoryId);
            budget.setSpentCent(0L);
            budget.setDeleted(0);
        }
        budget.setLimitCent(req.getLimitCent());
        budget.setAlertPercent(req.getAlertPercent() == null ? 80 : req.getAlertPercent());
        if (budget.getId() == null) {
            budgetMapper.insert(budget);
        } else {
            budgetMapper.updateById(budget);
        }
    }

    /** 月度预算进度列表：支出金额实时从账单聚合 */
    public List<BudgetVO> list(String month) {
        AccessGuard.requireFamily();
        List<TransactionRecord> expenses = transactionMapper.selectList(
                new LambdaQueryWrapper<TransactionRecord>()
                        .eq(TransactionRecord::getType, "EXPENSE")
                        .likeRight(TransactionRecord::getOccurredDate, month));

        return budgetMapper.selectList(new LambdaQueryWrapper<Budget>()
                        .eq(Budget::getMonth, month)
                        .orderByAsc(Budget::getCategoryId))
                .stream()
                .map(b -> toVO(b, expenses))
                .toList();
    }

    private BudgetVO toVO(Budget b, List<TransactionRecord> expenses) {
        boolean total = isTotal(b.getCategoryId());
        long spent = expenses.stream()
                .filter(r -> total || b.getCategoryId().equals(r.getCategoryId()))
                .mapToLong(TransactionRecord::getAmountCent)
                .sum();
        int percent = b.getLimitCent() == 0 ? 0 : (int) Math.round(spent * 100.0 / b.getLimitCent());
        String status = percent >= 100 ? "EXCEEDED" :
                (b.getAlertPercent() != null && percent >= b.getAlertPercent() ? "WARNING" : "NORMAL");
        String categoryName = null;
        Long voCategoryId = total ? null : b.getCategoryId();
        if (!total) {
            Category cat = categoryMapper.selectById(b.getCategoryId());
            categoryName = cat == null ? null : cat.getName();
        }
        return new BudgetVO(b.getId(), voCategoryId, categoryName, b.getMonth(),
                b.getLimitCent(), spent, percent, status, b.getAlertPercent());
    }

    static long normalizeCategoryId(Long categoryId) {
        return categoryId == null ? TOTAL_CATEGORY_ID : categoryId;
    }

    static boolean isTotal(Long categoryId) {
        return categoryId == null || categoryId == TOTAL_CATEGORY_ID;
    }
}
