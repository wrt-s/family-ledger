package com.family.ledger.api.aa;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/** AA 结算汇总 */
@Data
@AllArgsConstructor
public class SettlementSummaryVO {
    /** 各成员净额 */
    private List<BalanceVO> balances;
    /** 最小笔数结算方案：谁向谁转多少 */
    private List<TransferPlanVO> plans;
}
