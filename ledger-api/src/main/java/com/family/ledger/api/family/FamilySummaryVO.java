package com.family.ledger.api.family;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** 我加入的家庭摘要，用于切换家庭 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FamilySummaryVO {
    private Long id;
    private String name;
    private String role;
    private String roleName;
    private Integer memberCount;
    private Boolean current;
}
