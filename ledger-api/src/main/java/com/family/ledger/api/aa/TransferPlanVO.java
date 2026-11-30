package com.family.ledger.api.aa;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 结算建议：A 应付给 B 指定金额 */
@Data
@AllArgsConstructor
public class TransferPlanVO {
    private Long fromUserId;
    private String fromNickname;
    private Long toUserId;
    private String toNickname;
    private Long amountCent;
}
