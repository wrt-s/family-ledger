package com.family.ledger.app.budget.entity;

import com.family.ledger.app.support.BaseEntity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 预算。categoryId=0 表示家庭月度总预算（对外 VO 仍输出 null）。
 * spentCent 查询时实时聚合，不依赖增量累加。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("budget")
public class Budget extends BaseEntity {

    @TableField("category_id")
    private Long categoryId;

    /** yyyy-MM */
    private String month;

    @TableField("limit_cent")
    private Long limitCent;

    @TableField("spent_cent")
    private Long spentCent;

    @TableField("alert_percent")
    private Integer alertPercent;
}
