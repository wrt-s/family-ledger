package com.family.ledger.app.report;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.family.ledger.api.report.*;
import com.family.ledger.app.ledger.entity.Account;
import com.family.ledger.app.ledger.entity.Category;
import com.family.ledger.app.family.entity.FamilyMember;
import com.family.ledger.app.transaction.entity.TransactionRecord;
import com.family.ledger.app.ledger.mapper.AccountMapper;
import com.family.ledger.app.ledger.mapper.CategoryMapper;
import com.family.ledger.app.family.mapper.FamilyMemberMapper;
import com.family.ledger.app.transaction.mapper.TransactionMapper;
import com.family.ledger.common.AccessGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 报表服务：在内存中聚合。家庭级数据量小（ monthly 数百笔），
 * 用 Java 流聚合比写复杂 SQL 更好维护；若将来单家庭数据量上万再改为 SQL 聚合。
 * 所有查询都走租户插件，天然只统计当前家庭。
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private final TransactionMapper transactionMapper;
    private final CategoryMapper categoryMapper;
    private final FamilyMemberMapper memberMapper;
    private final AccountMapper accountMapper;

    /** 指定月份的报表总览 */
    public ReportOverviewVO overview(String month) {
        AccessGuard.requireFamily();
        // 期初流水不计入当月收支笔数与金额
        List<TransactionRecord> records = monthRecords(month).stream()
                .filter(r -> !"OPENING".equals(r.getType()))
                .toList();

        long expense = records.stream()
                .filter(r -> "EXPENSE".equals(r.getType()))
                .mapToLong(TransactionRecord::getAmountCent).sum();
        long income = records.stream()
                .filter(r -> "INCOME".equals(r.getType()))
                .mapToLong(TransactionRecord::getAmountCent).sum();

        int expenseCount = (int) records.stream().filter(r -> "EXPENSE".equals(r.getType())).count();
        return new ReportOverviewVO(month, expense, income, income - expense,
                records.size(), expenseCount, categoryStats(records, expense), memberStats(records));
    }

    /** 近 N 个月的收支趋势 */
    public List<TrendVO> trend(int months) {
        AccessGuard.requireFamily();
        List<TrendVO> result = new ArrayList<>();
        LocalDateCursor cursor = new LocalDateCursor(months);
        for (String month : cursor.months()) {
            List<TransactionRecord> rs = monthRecords(month);
            long expense = rs.stream().filter(r -> "EXPENSE".equals(r.getType()))
                    .mapToLong(TransactionRecord::getAmountCent).sum();
            long income = rs.stream().filter(r -> "INCOME".equals(r.getType()))
                    .mapToLong(TransactionRecord::getAmountCent).sum();
            result.add(new TrendVO(month, expense, income));
        }
        return result;
    }

    /**
     * 账户余额对账：从流水重放每个账户应有余额，与 account.balance_cent 比对。
     * 重放规则：OPENING/INCOME 增加；EXPENSE 减少；TRANSFER 转出减、转入加。
     */
    public List<AccountReconcileVO> reconcile() {
        AccessGuard.requireFamily();
        List<Account> accounts = accountMapper.selectList(null);
        List<TransactionRecord> all = transactionMapper.selectList(null);
        List<AccountReconcileVO> result = new ArrayList<>();
        for (Account a : accounts) {
            long calc = 0L;
            for (TransactionRecord r : all) {
                long amt = r.getAmountCent() == null ? 0L : r.getAmountCent();
                switch (r.getType()) {
                    case "OPENING", "INCOME" -> {
                        if (a.getId().equals(r.getAccountId())) calc += amt;
                    }
                    case "EXPENSE" -> {
                        if (a.getId().equals(r.getAccountId())) calc -= amt;
                    }
                    case "TRANSFER" -> {
                        if (a.getId().equals(r.getAccountId())) calc -= amt;
                        if (a.getId().equals(r.getToAccountId())) calc += amt;
                    }
                    default -> { /* 未知类型忽略 */ }
                }
            }
            long balance = a.getBalanceCent() == null ? 0L : a.getBalanceCent();
            result.add(new AccountReconcileVO(a.getId(), a.getName(), a.getType(),
                    balance, calc, balance - calc, a.getArchived() != null && a.getArchived() == 1));
        }
        return result;
    }

    /** 导出指定月份的账单流水为 CSV 文本（不含期初流水） */
    public String exportCsv(String month) {
        AccessGuard.requireFamily();
        List<TransactionRecord> records = monthRecords(month).stream()
                .filter(r -> !"OPENING".equals(r.getType()))
                .sorted(Comparator.comparing(TransactionRecord::getOccurredDate))
                .toList();
        Map<Long, String> memberNames = memberMapper.selectList(null).stream()
                .collect(Collectors.toMap(FamilyMember::getUserId, FamilyMember::getNickname, (a, b) -> a));
        Map<Long, String> categoryNames = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName, (a, b) -> a));
        Map<Long, String> accountNames = accountMapper.selectList(null).stream()
                .collect(Collectors.toMap(Account::getId, Account::getName, (a, b) -> a));

        StringBuilder sb = new StringBuilder();
        sb.append("日期,类型,金额(元),分类,账户,转入账户,记账人,备注\n");
        for (TransactionRecord r : records) {
            String type = switch (r.getType()) {
                case "EXPENSE" -> "支出";
                case "INCOME" -> "收入";
                case "TRANSFER" -> "转账";
                default -> r.getType();
            };
            sb.append(r.getOccurredDate()).append(',')
                    .append(type).append(',')
                    .append(String.format("%.2f", (r.getAmountCent() == null ? 0 : r.getAmountCent()) / 100.0)).append(',')
                    .append(csv(categoryNames.get(r.getCategoryId()))).append(',')
                    .append(csv(accountNames.get(r.getAccountId()))).append(',')
                    .append(csv(accountNames.get(r.getToAccountId()))).append(',')
                    .append(csv(memberNames.get(r.getMemberId()))).append(',')
                    .append(csv(r.getRemark())).append('\n');
        }
        return sb.toString();
    }

    /** CSV 字段转义：内含逗号/引号/换行时用双引号包裹并转义引号 */
    private static String csv(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private List<TransactionRecord> monthRecords(String month) {
        return transactionMapper.selectList(new LambdaQueryWrapper<TransactionRecord>()
                .likeRight(TransactionRecord::getOccurredDate, month));
    }

    /** 分类占比：按分类聚合支出金额 */
    private List<CategoryStatVO> categoryStats(List<TransactionRecord> records, long totalExpense) {
        Map<Long, Category> cats = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(Category::getId, c -> c, (a, b) -> a));

        Map<Long, Long> grouped = records.stream()
                .filter(r -> "EXPENSE".equals(r.getType()) && r.getCategoryId() != null)
                .collect(Collectors.groupingBy(TransactionRecord::getCategoryId,
                        Collectors.summingLong(TransactionRecord::getAmountCent)));

        return grouped.entrySet().stream()
                .map(e -> {
                    Category cat = cats.get(e.getKey());
                    String name = cat == null ? "未分类" : cat.getName();
                    String icon = cat == null ? null : cat.getIcon();
                    return new CategoryStatVO(e.getKey(), name, icon, e.getValue(),
                            totalExpense == 0 ? 0 : (int) Math.round(e.getValue() * 100.0 / totalExpense));
                })
                .sorted(Comparator.comparing(CategoryStatVO::getAmountCent).reversed())
                .toList();
    }

    /** 成员贡献：各成员记录的收入/支出笔数与金额（双向） */
    private List<MemberStatVO> memberStats(List<TransactionRecord> records) {
        Map<Long, String> memberNames = memberMapper.selectList(null).stream()
                .collect(Collectors.toMap(FamilyMember::getUserId, FamilyMember::getNickname, (a, b) -> a));

        Map<Long, List<TransactionRecord>> grouped = records.stream()
                .filter(r -> r.getMemberId() != null)
                .filter(r -> "EXPENSE".equals(r.getType()) || "INCOME".equals(r.getType()))
                .collect(Collectors.groupingBy(TransactionRecord::getMemberId));

        return grouped.entrySet().stream()
                .map(e -> {
                    List<TransactionRecord> rs = e.getValue();
                    long expense = rs.stream().filter(r -> "EXPENSE".equals(r.getType()))
                            .mapToLong(TransactionRecord::getAmountCent).sum();
                    long income = rs.stream().filter(r -> "INCOME".equals(r.getType()))
                            .mapToLong(TransactionRecord::getAmountCent).sum();
                    int expenseCount = (int) rs.stream().filter(r -> "EXPENSE".equals(r.getType())).count();
                    int incomeCount = (int) rs.stream().filter(r -> "INCOME".equals(r.getType())).count();
                    return new MemberStatVO(e.getKey(), memberNames.getOrDefault(e.getKey(), "unknown"),
                            expense, expenseCount, income, incomeCount);
                })
                .sorted(Comparator.comparing(MemberStatVO::getExpenseCent).reversed())
                .toList();
    }

    /** 生成最近 n 个月的 yyyy-MM 序列 */
    private static class LocalDateCursor {
        private final int n;
        LocalDateCursor(int n) { this.n = Math.max(1, Math.min(n, 24)); }
        List<String> months() {
            List<String> list = new ArrayList<>();
            java.time.YearMonth ym = java.time.YearMonth.now();
            for (int i = n - 1; i >= 0; i--) {
                list.add(ym.minusMonths(i).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM")));
            }
            return list;
        }
    }
}
