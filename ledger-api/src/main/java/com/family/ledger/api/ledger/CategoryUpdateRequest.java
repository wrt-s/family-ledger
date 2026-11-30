package com.family.ledger.api.ledger;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CategoryUpdateRequest {
    @NotBlank
    private String name;
    private String icon;
    private Integer sort;
    /** 归档标记，null 表示不改变 */
    private Boolean archived;
}
