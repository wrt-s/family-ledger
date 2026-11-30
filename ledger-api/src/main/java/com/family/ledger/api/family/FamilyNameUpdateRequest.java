package com.family.ledger.api.family;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class FamilyNameUpdateRequest {
    @NotBlank(message = "家庭名称不能为空")
    @Size(max = 30, message = "家庭名称不能超过 30 个字符")
    private String name;
}
