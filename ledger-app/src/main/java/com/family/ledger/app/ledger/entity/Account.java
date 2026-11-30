package com.family.ledger.app.ledger.entity;

import com.family.ledger.app.support.BaseEntity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 资金账户: CASH/DEBIT/CREDIT/WECHAT/ALIPAY */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("account")
public class Account extends BaseEntity {
    private String name;
    private String type;

    @TableField("balance_cent")
    private Long balanceCent;

    private String icon;

    @TableField("sort_order")
    private Integer sortOrder;

    /** 0=正常，1=已归档（不参与新建账单，余额与流水保留） */
    private Integer archived;
}
