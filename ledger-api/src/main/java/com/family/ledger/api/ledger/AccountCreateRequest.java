package com.family.ledger.api.ledger;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Data;

@Data
public class AccountCreateRequest {
    @NotNull
    private String name;

    @NotNull
    private String type;

    @PositiveOrZero
    private Long initialBalanceCent = 0L;

    private String icon;
}
