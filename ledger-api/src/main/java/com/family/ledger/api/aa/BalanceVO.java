package com.family.ledger.api.aa;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 单个成员的净结算结果。positive=应收，negative=应付，settlement 为净额绝对值。 */
@Data
@AllArgsConstructor
public class BalanceVO {
    private Long userId;
    private String nickname;
    /** 垫付总额（分）：该成员为别人垫付的部分 */
    private Long paidForOthersCent;
    /** 应分摊总额（分）：别人为该成员垫付的部分 */
    private Long owedByOthersCent;
    /** 净额（分）：paidForOthers - owedByOthers，正=别人欠他 */
    private Long netCent;
}
