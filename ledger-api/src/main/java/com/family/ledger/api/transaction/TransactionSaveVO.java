package com.family.ledger.api.transaction;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 记账/改账结果：成功落库，预算超支仅提示不拦截。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionSaveVO {
    private Long id;
    /** 是否触及月度总预算或分类预算上限 */
    private Boolean budgetExceeded;
    private String budgetMessage;
}
