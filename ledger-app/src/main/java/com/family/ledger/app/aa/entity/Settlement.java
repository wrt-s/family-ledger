package com.family.ledger.app.aa.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.family.ledger.app.support.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/** 成员结算记录（还款） */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("settlement")
public class Settlement extends BaseEntity {

    @TableField("from_user_id")
    private Long fromUserId;

    @TableField("to_user_id")
    private Long toUserId;

    @TableField("amount_cent")
    private Long amountCent;

    private String remark;

    @TableField("occurred_date")
    private LocalDate occurredDate;
}
