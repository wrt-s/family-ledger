package com.family.ledger.app.family.entity;

import com.family.ledger.app.support.BaseEntity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 家庭。继承 BaseEntity 自带 family_id，这里 family_id 即自身主键 ID。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("family")
public class Family extends BaseEntity {
    private String name;
    /** 邀请码，加入家庭用 */
    @com.baomidou.mybatisplus.annotation.TableField("invite_code")
    private String inviteCode;
    /** 创建者用户 ID */
    @com.baomidou.mybatisplus.annotation.TableField("owner_id")
    private Long ownerId;
}
