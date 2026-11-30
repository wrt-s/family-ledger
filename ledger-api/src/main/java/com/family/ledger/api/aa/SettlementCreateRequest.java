package com.family.ledger.api.aa;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

/** 记录一笔结算（还款） */
@Data
public class SettlementCreateRequest {
    @NotNull(message = "付款人不能为空")
    private Long fromUserId;
    @NotNull(message = "收款人不能为空")
    private Long toUserId;
    @NotNull(message = "金额不能为空")
    private Long amountCent;
    private String remark;
    private LocalDate occurredDate;
}
