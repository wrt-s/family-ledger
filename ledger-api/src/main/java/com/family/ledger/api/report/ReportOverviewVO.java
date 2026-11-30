package com.family.ledger.api.report;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/** 报表总览 */
@Data
@AllArgsConstructor
public class ReportOverviewVO {
    private String month;
    private Long totalExpenseCent;
    private Long totalIncomeCent;
    private Long balanceCent;
    /** 本月流水总笔数（含转账，不含期初） */
    private Integer transactionCount;
    /** 本月支出笔数 */
    private Integer expenseCount;
    private List<CategoryStatVO> categoryStats;
    private List<MemberStatVO> memberStats;
}
