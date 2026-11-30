package com.family.ledger.app.auth;

import com.family.ledger.api.auth.LoginRequest;
import com.family.ledger.api.auth.LoginResponse;
import com.family.ledger.api.auth.RegisterRequest;
import com.family.ledger.app.config.RateLimitService;
import com.family.ledger.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** 认证接口：注册、登录，无需 token */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final RateLimitService rateLimitService;

    @PostMapping("/register")
    public Result<Long> register(@Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        rateLimitService.check("auth:register:" + clientIp(http), 10, 60_000);
        rateLimitService.check("auth:register:user:" + req.getUsername(), 5, 60_000);
        return Result.ok(authService.register(req));
    }

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        rateLimitService.check("auth:login:" + clientIp(http), 30, 60_000);
        rateLimitService.check("auth:login:user:" + req.getUsername(), 10, 60_000);
        return Result.ok(authService.login(req));
    }

    private static String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }
}
