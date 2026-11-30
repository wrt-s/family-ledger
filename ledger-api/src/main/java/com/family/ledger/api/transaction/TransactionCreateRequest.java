package com.family.ledger.api.transaction;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 记一笔。amountCent 为整数分，前端传元时先乘 100。
 * type: EXPENSE 支出 / INCOME 收入 / TRANSFER 账户间转账（不计入收支统计）。
 */
@Data
public class TransactionCreateRequest {
    @NotNull
    @Positive
    private Long amountCent;

    @NotNull
    private Long accountId;

    /** 支出/收入必填；转账可不填 */
    private Long categoryId;

    private String type = "EXPENSE";

    /** 转账目标账户，仅 type=TRANSFER 时需要 */
    private Long toAccountId;

    private LocalDate occurredDate;

    private String remark;

    /**
     * AA 分摊成员 userId 列表（含垫付人），仅 EXPENSE 有效。
     * 为空/不传表示不分摊。传入后按人数均分，垫付人自己的份额标记为已结。
     */
    private List<Long> shareUserIds;

    /* ==================== 多币种（可选） ==================== */
    /** 原币币种代码，如 USD/HKD/JPY；不传视为 CNY */
    private String currency;
    /** 原币金额（原币最小单位，如美分/日元）；多币种时必填 */
    private Long originalAmountCent;
    /** 原币→人民币汇率：人民币 = 原币金额 × 汇率；多币种时必填 */
    private java.math.BigDecimal exchangeRate;
}
