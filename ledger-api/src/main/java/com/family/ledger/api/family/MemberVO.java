package com.family.ledger.api.family;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class MemberVO {
    private Long id;
    private Long userId;
    private String nickname;
    private String role;
    private String roleName;
}
