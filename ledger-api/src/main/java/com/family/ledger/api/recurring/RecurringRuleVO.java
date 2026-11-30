package com.family.ledger.api.recurring;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class RecurringRuleVO {
    private String id;
    private String name;
    private Long amountCent;
    private String type;
    private String accountId;
    private String accountName;
    private String categoryId;
    private String categoryName;
    private Integer dayOfMonth;
    private String remark;
    private Boolean enabled;
    private String lastRunMonth;
    private LocalDateTime createdAt;
}
