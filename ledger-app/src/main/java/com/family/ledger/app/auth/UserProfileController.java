package com.family.ledger.app.auth;

import com.family.ledger.api.auth.AvatarUpdateRequest;
import com.family.ledger.app.config.RateLimitService;
import com.family.ledger.common.BizException;
import com.family.ledger.common.Result;
import com.family.ledger.common.ResultCode;
import com.family.ledger.common.TenantContext;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 当前登录用户资料：更换头像等，需 token */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserProfileController {

    private final AvatarService avatarService;
    private final RateLimitService rateLimitService;

    @PutMapping("/avatar")
    public Result<Map<String, String>> updateAvatar(@Valid @RequestBody AvatarUpdateRequest req) {
        Long userId = TenantContext.getUserId();
        if (userId == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        rateLimitService.check("user:avatar:" + userId, 10, 60_000);
        String avatar = avatarService.updateAvatar(userId, req.getImageBase64());
        return Result.ok(Map.of("avatar", avatar));
    }
}