package com.family.ledger.api.family;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class FamilySwitchRequest {
    @NotNull
    private Long familyId;
}
