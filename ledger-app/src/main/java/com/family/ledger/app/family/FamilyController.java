package com.family.ledger.app.family;

import com.family.ledger.api.auth.LoginResponse;
import com.family.ledger.api.family.*;
import com.family.ledger.app.config.RateLimitService;
import com.family.ledger.common.Result;
import com.family.ledger.common.TenantContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/family")
@RequiredArgsConstructor
public class FamilyController {

    private final FamilyService familyService;
    private final RateLimitService rateLimitService;

    @PostMapping("/create")
    public Result<FamilyVO> create(@Valid @RequestBody FamilyCreateRequest req, HttpServletRequest http) {
        rateLimitService.check("family:create:" + TenantContext.getUserId(), 5, 60_000);
        return Result.ok(familyService.create(req, TenantContext.getUserId()));
    }

    @PostMapping("/join")
    public Result<FamilyVO> join(@Valid @RequestBody FamilyJoinRequest req, HttpServletRequest http) {
        rateLimitService.check("family:join:" + clientIp(http), 20, 60_000);
        rateLimitService.check("family:join:code:" + req.getInviteCode(), 15, 60_000);
        return Result.ok(familyService.join(req, TenantContext.getUserId()));
    }

    @GetMapping("/members")
    public Result<List<MemberVO>> members() {
        return Result.ok(familyService.listMembers());
    }

    @GetMapping("/info")
    public Result<FamilyVO> info() {
        return Result.ok(familyService.info());
    }

    /** 修改家庭名称，仅户主 */
    @PutMapping("/name")
    public Result<Void> updateName(@Valid @RequestBody FamilyNameUpdateRequest req) {
        familyService.updateName(req.getName());
        return Result.ok();
    }

    /** 我的家庭列表（用于多家庭切换） */
    @GetMapping("/list")
    public Result<List<FamilySummaryVO>> list() {
        return Result.ok(familyService.listMyFamilies(TenantContext.getUserId()));
    }

    /** 切换当前家庭，返回带新 JWT 的家庭信息 */
    @PostMapping("/switch")
    public Result<FamilyVO> switchFamily(@Valid @RequestBody FamilySwitchRequest req) {
        return Result.ok(familyService.switchFamily(TenantContext.getUserId(), req.getFamilyId()));
    }

    /** 任命/撤销管理员：{"role":"ADMIN"|"MEMBER"} */
    @PutMapping("/members/{userId}/role")
    public Result<Void> updateRole(@PathVariable Long userId, @Valid @RequestBody MemberRoleRequest req) {
        familyService.updateRole(TenantContext.getUserId(), userId, req.getRole());
        return Result.ok();
    }

    /** 踢出成员 */
    @DeleteMapping("/members/{userId}")
    public Result<Void> removeMember(@PathVariable Long userId) {
        familyService.removeMember(TenantContext.getUserId(), userId);
        return Result.ok();
    }

    /** 退出当前家庭，返回刷新后的 JWT（无当前家庭） */
    @PostMapping("/leave")
    public Result<LoginResponse> leave() {
        return Result.ok(familyService.leave(TenantContext.getUserId()));
    }

    /** 修改我的昵称 */
    @PutMapping("/my-nickname")
    public Result<Void> updateMyNickname(@Valid @RequestBody NicknameUpdateRequest req) {
        familyService.updateMyNickname(TenantContext.getUserId(), req.getNickname());
        return Result.ok();
    }

    /** 重置邀请码（仅户主），返回新邀请码 */
    @PostMapping("/reset-invite")
    public Result<String> resetInviteCode() {
        return Result.ok(familyService.resetInviteCode());
    }

    /** 解散家庭（仅户主） */
    @PostMapping("/dissolve")
    public Result<Void> dissolve() {
        familyService.dissolve(TenantContext.getUserId());
        return Result.ok();
    }

    /** 转让户主，返回操作者刷新后的 JWT（角色变为管理员） */
    @PostMapping("/transfer-owner")
    public Result<LoginResponse> transferOwner(@Valid @RequestBody TransferOwnerRequest req) {
        return Result.ok(familyService.transferOwner(TenantContext.getUserId(), req.getUserId()));
    }

    private static String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }
}
