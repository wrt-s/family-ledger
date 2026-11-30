package com.family.ledger.app.family.entity;

import com.family.ledger.app.support.BaseEntity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 家庭成员。role: OWNER 创建者 / ADMIN 管理员 / MEMBER 普通成员。
 * 成员表同样带 family_id，受租户插件保护。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("family_member")
public class FamilyMember extends BaseEntity {
    @TableField("user_id")
    private Long userId;

    @TableField("nickname")
    private String nickname;

    @TableField("role")
    private String role;
}
