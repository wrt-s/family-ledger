package com.family.ledger.api.family;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class FamilyJoinRequest {
    @NotBlank(message = "邀请码不能为空")
    private String inviteCode;
}
