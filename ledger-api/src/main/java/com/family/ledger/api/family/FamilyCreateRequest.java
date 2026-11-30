package com.family.ledger.api.family;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class FamilyCreateRequest {
    @NotBlank(message = "家庭名称不能为空")
    private String name;
}
