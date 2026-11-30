package com.family.ledger.api.ledger;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CategoryCreateRequest {
    @NotNull
    private String name;

    /** EXPENSE / INCOME */
    @NotNull
    private String type;

    private String icon;
    private Integer sort = 0;
}
