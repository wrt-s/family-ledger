package com.family.ledger.api.auth;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class LoginResponse {
    private String token;
    private Long userId;
    private String username;
    private String nickname;
    private Long familyId;
    private String role;
    /** 头像短路径，如 /api/public/avatars/xxx.jpg，未设置时为 null */
    private String avatar;
}
