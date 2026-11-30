package com.family.ledger.api.report;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 成员贡献排行：收支双向统计 */
@Data
@AllArgsConstructor
public class MemberStatVO {
    private Long memberId;
    private String memberName;
    private Long expenseCent;
    private Integer expenseCount;
    private Long incomeCent;
    private Integer incomeCount;
}
