package com.family.ledger.app.notification.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.family.ledger.app.support.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("notification")
public class Notification extends BaseEntity {
    @TableField("user_id")
    private Long userId;
    private String type;
    private String title;
    private String content;
    @TableField("link_page")
    private String linkPage;
    @TableField("read_flag")
    private Integer readFlag;
}
