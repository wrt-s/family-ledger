package com.family.ledger.api.transaction;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class TransactionVO {
    private Long id;
    private Long amountCent;
    private String type;
    private Long accountId;
    private String accountName;
    /** 转账目标账户 */
    private Long toAccountId;
    private String toAccountName;
    private Long categoryId;
    private String categoryName;
    private Long memberId;
    private String memberName;
    private LocalDate occurredDate;
    private String remark;
    private LocalDateTime createdAt;

    /* 多币种展示信息：CNY 记账时以下字段为 null */
    /** 原币币种代码 */
    private String currency;
    /** 原币金额（原币最小单位） */
    private Long originalAmountCent;
    /** 原币→人民币汇率 */
    private java.math.BigDecimal exchangeRate;
}
