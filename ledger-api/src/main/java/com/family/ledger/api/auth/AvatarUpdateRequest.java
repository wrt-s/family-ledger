package com.family.ledger.api.auth;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AvatarUpdateRequest {
    /** 头像图片的 base64，可带 data:image/...;base64, 前缀 */
    @NotBlank(message = "请选择头像图片")
    private String imageBase64;
}