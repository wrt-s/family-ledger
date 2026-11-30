package com.family.ledger.api.report;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 月度收支趋势，用于折线图 */
@Data
@AllArgsConstructor
public class TrendVO {
    private String month;
    private Long expenseCent;
    private Long incomeCent;
}
