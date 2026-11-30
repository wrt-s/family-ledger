package com.family.ledger.api.report;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 分类占比统计，用于饼图 */
@Data
@AllArgsConstructor
public class CategoryStatVO {
    private Long categoryId;
    private String categoryName;
    private String icon;
    private Long amountCent;
    private Integer percent;
}
