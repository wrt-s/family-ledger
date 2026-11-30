package com.family.ledger.api.ledger;

import lombok.Data;

@Data
public class AccountVO {
    private Long id;
    private String name;
    private String type;
    private Long balanceCent;
    private String icon;
    /** 是否已归档：归档账户不在新建账单列表展示，但余额与历史流水保留 */
    private Boolean archived;
}
