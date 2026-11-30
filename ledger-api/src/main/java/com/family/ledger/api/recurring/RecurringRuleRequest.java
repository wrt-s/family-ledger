package com.family.ledger.api.recurring;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RecurringRuleRequest {
    @NotBlank(message = "规则名称不能为空")
    private String name;
    @NotNull(message = "金额不能为空")
    private Long amountCent;
    @NotBlank(message = "类型不能为空")
    private String type;
    @NotNull(message = "账户不能为空")
    private Long accountId;
    private Long categoryId;
    @Min(value = 1, message = "日期需在 1-28 之间")
    @Max(value = 28, message = "日期需在 1-28 之间")
    private Integer dayOfMonth = 1;
    private String remark;
    private Integer enabled = 1;
}
