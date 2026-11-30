package com.family.ledger.app.ledger.entity;

import com.family.ledger.app.support.BaseEntity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 收支分类。type: EXPENSE / INCOME */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("category")
public class Category extends BaseEntity {
    private String name;
    private String type;
    private String icon;

    @TableField("sort_order")
    private Integer sortOrder;

    /** 是否系统预置，预置分类不允许删除 */
    @TableField("built_in")
    private Integer builtIn;

    /** 0=正常，1=已归档 */
    private Integer archived;
}
