package com.family.ledger.api.ai;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** 小票记账：上传小票图片解析成账单草稿。只解析，不写库。 */
@Data
public class ParseImageRequest {
    /** 图片 base64，可带 data:image/xxx;base64, 前缀 */
    @NotBlank(message = "请上传小票图片")
    private String image;

    /** 用户补充说明，可选，如「昨天的超市小票」 */
    private String remark;
}
