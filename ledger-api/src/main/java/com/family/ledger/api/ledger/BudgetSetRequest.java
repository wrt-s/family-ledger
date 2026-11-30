package com.family.ledger.api.ledger;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class BudgetSetRequest {
    /** 分类 ID，为空表示设置家庭月度总预算 */
    private Long categoryId;

    /** 月份，格式 yyyy-MM */
    @NotNull
    private String month;

    @NotNull
    @Positive
    private Long limitCent;

    /** 提醒阈值百分比，如 80 表示用掉 80% 时提醒 */
    private Integer alertPercent = 80;
}
