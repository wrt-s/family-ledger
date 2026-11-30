package com.family.ledger.api.family;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class MemberRoleRequest {
    /** ADMIN 或 MEMBER */
    @NotBlank
    private String role;
}
