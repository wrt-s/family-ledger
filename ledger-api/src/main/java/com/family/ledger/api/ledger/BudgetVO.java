package com.family.ledger.api.ledger;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class BudgetVO {
    private Long id;
    private Long categoryId;
    private String categoryName;
    private String month;
    private Long limitCent;
    private Long spentCent;
    private Integer percent;
    private String status;
    private Integer alertPercent;
}
