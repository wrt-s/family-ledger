package com.family.ledger.app.transaction.entity;

import com.family.ledger.app.support.BaseEntity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 账单流水。type: EXPENSE / INCOME / TRANSFER。
 * 账户余额变动与账单写入在同一事务内完成。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("ledger_transaction")
public class TransactionRecord extends BaseEntity {

    @TableField("amount_cent")
    private Long amountCent;

    /** EXPENSE / INCOME / TRANSFER */
    private String type;

    @TableField("account_id")
    private Long accountId;

    /** 转账时的目标账户 */
    @TableField("to_account_id")
    private Long toAccountId;

    @TableField("category_id")
    private Long categoryId;

    @TableField("member_id")
    private Long memberId;

    @TableField("occurred_date")
    private LocalDate occurredDate;

    private String remark;

    /** 来源: MANUAL 手工 / RULE 周期生成 / VOICE 语音 */
    private String source;

    /* 多币种：amountCent 恒为折算后的人民币分，以下字段仅供展示核对 */
    private String currency;

    @TableField("original_amount_cent")
    private Long originalAmountCent;

    @TableField("exchange_rate")
    private java.math.BigDecimal exchangeRate;
}
