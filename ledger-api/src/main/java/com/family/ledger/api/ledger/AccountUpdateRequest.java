package com.family.ledger.api.ledger;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AccountUpdateRequest {
    @NotBlank
    private String name;
    /** CASH/DEBIT/CREDIT/WECHAT/ALIPAY，可选不改 */
    private String type;
    private String icon;
    /** 归档标记，null 表示不改变 */
    private Boolean archived;
}
