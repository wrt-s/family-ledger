package com.family.ledger.api.report;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 账户余额对账：账面余额 vs 由流水重放的余额 */
@Data
@AllArgsConstructor
public class AccountReconcileVO {
    private Long accountId;
    private String accountName;
    private String accountType;
    /** 当前记录的余额（分） */
    private Long balanceCent;
    /** 由全部流水重放计算出的余额（分） */
    private Long calculatedCent;
    /** 差额 = balance - calculated，应为 0 */
    private Long diffCent;
    private Boolean archived;
}
