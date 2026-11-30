package com.family.ledger.api.family;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TransferOwnerRequest {
    /** 新户主的 userId */
    @NotNull
    private Long userId;
}
