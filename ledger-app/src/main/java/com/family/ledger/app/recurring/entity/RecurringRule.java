package com.family.ledger.app.recurring.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.family.ledger.app.support.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 周期记账规则：每月固定日期自动生成账单 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("recurring_rule")
public class RecurringRule extends BaseEntity {
    private String name;
    @TableField("amount_cent")
    private Long amountCent;
    private String type;
    @TableField("account_id")
    private Long accountId;
    @TableField("category_id")
    private Long categoryId;
    @TableField("member_id")
    private Long memberId;
    @TableField("day_of_month")
    private Integer dayOfMonth;
    private String remark;
    private Integer enabled;
    @TableField("last_run_month")
    private String lastRunMonth;
}
