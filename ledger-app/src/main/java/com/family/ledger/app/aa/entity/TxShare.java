package com.family.ledger.app.aa.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.family.ledger.app.support.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 账单 AA 分摊明细：一条 = 某成员应承担某笔账单的份额 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("tx_share")
public class TxShare extends BaseEntity {

    @TableField("tx_id")
    private Long txId;

    @TableField("user_id")
    private Long userId;

    @TableField("share_cent")
    private Long shareCent;

    /** 0=未结，1=已结（垫付人自己的份额默认已结） */
    private Integer settled;
}
