package com.family.ledger.api.family;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FamilyVO {
    private Long id;
    private String name;
    private String inviteCode;
    private Integer memberCount;
    private LocalDateTime createdAt;

    /** 创建/加入后签发的新 JWT，前端直接换会话，无需再登一次 */
    private String token;
    private Long userId;
    private String username;
    private String nickname;
    private String role;
}
