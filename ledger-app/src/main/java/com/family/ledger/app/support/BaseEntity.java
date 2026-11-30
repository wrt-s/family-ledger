package com.family.ledger.app.support;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 基础实体。所有业务表都带 family_id，由 MyBatis-Plus 多租户插件自动注入过滤条件，
 * 业务代码无需手写 WHERE family_id = ?，从框架层面杜绝越权读取。
 */
@Data
public abstract class BaseEntity implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 家庭 ID，租户隔离字段 */
    @TableField("family_id")
    private Long familyId;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    /** 逻辑删除，保留数据便于对账 */
    @TableLogic
    @TableField("deleted")
    private Integer deleted;
}
