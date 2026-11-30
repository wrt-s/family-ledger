package com.family.ledger.app.budget;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.family.ledger.app.budget.entity.Budget;
import com.family.ledger.app.budget.mapper.BudgetMapper;
import com.family.ledger.app.transaction.entity.TransactionRecord;
import com.family.ledger.app.transaction.mapper.TransactionMapper;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * 预算拦截守卫。写入支出账单前校验是否会突破月度总预算或分类预算。
 *
 * 通过 app.budget.block-exceeded 控制是否硬拦截：
 * - true（默认）：超支抛 BUDGET_EXCEEDED，账单不落库；
 * - false：仅由前端根据预算进度提示，保持旧的"只提醒"行为。
 *
 * 金额口径与 BudgetService.list() 一致：从账单实时 SUM，spentCent 不作为依据。
 */
@Component
@RequiredArgsConstructor
public class BudgetGuard {

    private final BudgetMapper budgetMapper;
    private final TransactionMapper transactionMapper;

    @Value("${app.budget.block-exceeded:true}")
    private boolean blockExceeded;

    /**
     * 校验一笔支出是否会突破预算。
     *
     * @param occurredDate 账单日期，决定归属月份
     * @param categoryId   分类 ID，可为 null
     * @param amountCent   本次支出金额（分）
     * @param excludeTxId  编辑账单时排除自身，避免把自己算进"已花"
     */
    public void checkExpense(LocalDate occurredDate, Long categoryId, long amountCent, Long excludeTxId) {
        if (!blockExceeded || amountCent <= 0) {
            return;
        }
        String month = YearMonth.from(occurredDate == null ? LocalDate.now() : occurredDate).toString();

        List<TransactionRecord> expenses = transactionMapper.selectList(
                new LambdaQueryWrapper<TransactionRecord>()
                        .eq(TransactionRecord::getType, "EXPENSE")
                        .likeRight(TransactionRecord::getOccurredDate, month)
                        .ne(excludeTxId != null, TransactionRecord::getId, excludeTxId));
        long spent = expenses.stream().mapToLong(TransactionRecord::getAmountCent).sum();

        List<Budget> budgets = budgetMapper.selectList(
                new LambdaQueryWrapper<Budget>().eq(Budget::getMonth, month));
        if (budgets.isEmpty()) {
            return;
        }

        long totalLimit = -1L;
        Long categoryLimit = null;
        for (Budget b : budgets) {
            Long cid = b.getCategoryId();
            if (cid == null || cid == BudgetService.TOTAL_CATEGORY_ID) {
                totalLimit = b.getLimitCent();
            } else if (categoryId != null && cid.equals(categoryId)) {
                categoryLimit = b.getLimitCent();
            }
        }

        if (totalLimit >= 0 && spent + amountCent > totalLimit) {
            throw new BizException(ResultCode.BUDGET_EXCEEDED.getCode(),
                    "月度总预算将超支：已用 " + yuan(spent) + " 元，预算 " + yuan(totalLimit) + " 元");
        }
        if (categoryLimit != null) {
            long categorySpent = expenses.stream()
                    .filter(r -> categoryId.equals(r.getCategoryId()))
                    .mapToLong(TransactionRecord::getAmountCent)
                    .sum();
            if (categorySpent + amountCent > categoryLimit) {
                throw new BizException(ResultCode.BUDGET_EXCEEDED.getCode(),
                        "分类预算将超支：本月该分类已用 " + yuan(categorySpent) + " 元，预算 " + yuan(categoryLimit) + " 元");
            }
        }
    }

    private static String yuan(long cent) {
        return String.format("%.2f", cent / 100.0);
    }
}
