package com.family.ledger.api.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 一句话记账：把用户描述解析成账单草稿。只解析，不写库。 */
@Data
public class ParseTextRequest {
    @NotBlank(message = "请输入要记账的内容")
    @Size(max = 200, message = "内容过长，请精简后重试")
    private String text;
}
