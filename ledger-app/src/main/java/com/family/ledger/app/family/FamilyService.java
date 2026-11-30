package com.family.ledger.app.family;

import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.family.ledger.api.auth.LoginResponse;
import com.family.ledger.api.family.*;
import com.family.ledger.app.auth.AuthService;
import com.family.ledger.app.auth.entity.SysUser;
import com.family.ledger.app.auth.mapper.SysUserMapper;
import com.family.ledger.app.family.entity.Family;
import com.family.ledger.app.family.entity.FamilyMember;
import com.family.ledger.app.family.mapper.FamilyMapper;
import com.family.ledger.app.family.mapper.FamilyMemberMapper;
import com.family.ledger.app.ledger.DefaultDataInitializer;
import com.family.ledger.common.AccessGuard;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import com.family.ledger.common.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 家庭服务：创建家庭、邀请码加入、成员列表。
 * 创建/加入成功后直接签发新 JWT，前端无需再用密码重登。
 */
@Service
@RequiredArgsConstructor
public class FamilyService {

    private final FamilyMapper familyMapper;
    private final FamilyMemberMapper memberMapper;
    private final SysUserMapper userMapper;
    private final DefaultDataInitializer defaultDataInitializer;
    private final AuthService authService;

    /** 家庭成员上限，防止被当作公共账本滥用 */
    private static final int MAX_MEMBERS = 20;

    @Transactional
    public FamilyVO create(FamilyCreateRequest req, Long userId) {
        Long prevFamily = TenantContext.getFamilyId();
        String prevRole = TenantContext.getRole();
        try {
            Family family = new Family();
            family.setId(IdWorker.getId());
            family.setName(req.getName());
            family.setInviteCode(generateUniqueInviteCode());
            family.setOwnerId(userId);
            TenantContext.set(family.getId(), userId, "OWNER");
            familyMapper.insertFamily(family);

            FamilyMember owner = new FamilyMember();
            owner.setFamilyId(family.getId());
            owner.setUserId(userId);
            owner.setNickname("户主");
            owner.setRole("OWNER");
            owner.setDeleted(0);
            memberMapper.insert(owner);

            SysUser user = userMapper.selectById(userId);
            user.setCurrentFamilyId(family.getId());
            userMapper.updateById(user);

            defaultDataInitializer.init(family.getId());

            return toVo(family, 1, authService.issueLoginResponse(user));
        } finally {
            restoreContext(prevFamily, userId, prevRole);
        }
    }

    @Transactional
    public FamilyVO join(FamilyJoinRequest req, Long userId) {
        Family family = familyMapper.findByInviteCode(req.getInviteCode());
        if (family == null) {
            throw new BizException(ResultCode.INVITE_INVALID);
        }

        Long prevFamily = TenantContext.getFamilyId();
        String prevRole = TenantContext.getRole();
        try {
            FamilyMember exist = memberMapper.findRole(userId, family.getId());
            TenantContext.set(family.getId(), userId, exist == null ? "MEMBER" : exist.getRole());
            // 锁家庭行后再数成员，避免并发超员
            familyMapper.lockById(family.getId());

            Long count = memberMapper.selectCount(new LambdaQueryWrapper<FamilyMember>());
            if (exist == null) {
                if (count != null && count >= MAX_MEMBERS) {
                    throw new BizException(ResultCode.FAMILY_FULL);
                }
                SysUser current = userMapper.selectById(userId);
                FamilyMember softDeleted = memberMapper.findAny(userId, family.getId());
                if (softDeleted != null && softDeleted.getDeleted() != null && softDeleted.getDeleted() != 0) {
                    // 恢复原角色；若曾是户主但当前户主已是他人，则降为成员
                    String reviveRole = softDeleted.getRole();
                    if (reviveRole == null || reviveRole.isBlank()) {
                        reviveRole = "MEMBER";
                    } else if ("OWNER".equals(reviveRole) && !userId.equals(family.getOwnerId())) {
                        reviveRole = "MEMBER";
                    }
                    memberMapper.revive(softDeleted.getId(), current.getNickname(), reviveRole);
                } else if (softDeleted == null) {
                    FamilyMember member = new FamilyMember();
                    member.setFamilyId(family.getId());
                    member.setUserId(userId);
                    member.setNickname(current.getNickname());
                    member.setRole("MEMBER");
                    member.setDeleted(0);
                    memberMapper.insert(member);
                }
                count = (count == null ? 0 : count) + 1;
            }

            SysUser user = userMapper.selectById(userId);
            user.setCurrentFamilyId(family.getId());
            userMapper.updateById(user);

            defaultDataInitializer.init(family.getId());

            return toVo(family, count == null ? 1 : count.intValue(), authService.issueLoginResponse(user));
        } finally {
            restoreContext(prevFamily, userId, prevRole);
        }
    }

    private void restoreContext(Long familyId, Long userId, String role) {
        if (familyId == null) {
            TenantContext.clear();
        } else {
            TenantContext.set(familyId, userId, role);
        }
    }

    public FamilyVO info() {
        Long familyId = AccessGuard.requireFamily();
        Family family = familyMapper.selectById(familyId);
        if (family == null) {
            throw new BizException(ResultCode.FAMILY_NOT_JOINED);
        }
        Long count = memberMapper.selectCount(new LambdaQueryWrapper<FamilyMember>());
        FamilyVO vo = toVo(family, count == null ? 0 : count.intValue(), null);
        // 邀请码仅户主/管理员可见，普通成员不可外传
        if (!AccessGuard.isManager()) {
            vo.setInviteCode(null);
        }
        return vo;
    }

    /**
     * 修改家庭名称。仅户主可操作——家庭名是家庭身份标识，管理员也不能改。
     */
    @Transactional
    public void updateName(String name) {
        AccessGuard.requireOwner();
        Long familyId = TenantContext.getFamilyId();
        Family family = familyMapper.selectById(familyId);
        if (family == null) {
            throw new BizException(ResultCode.FAMILY_NOT_JOINED);
        }
        family.setName(name.trim());
        familyMapper.updateById(family);
    }

    public List<MemberVO> listMembers() {
        Long familyId = AccessGuard.requireFamily();
        return memberMapper.selectList(new LambdaQueryWrapper<FamilyMember>()
                        .eq(FamilyMember::getFamilyId, familyId))
                .stream()
                .map(m -> new MemberVO(m.getId(), m.getUserId(), m.getNickname(),
                        m.getRole(), roleName(m.getRole())))
                .toList();
    }

    /**
     * 任命/撤销管理员。仅 OWNER 可操作；不能改自己，也不能操作 OWNER。
     */
    @Transactional
    public void updateRole(Long operatorId, Long targetUserId, String role) {
        AccessGuard.requireOwner();
        if (operatorId.equals(targetUserId)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "不能修改自己的角色");
        }
        if (!"ADMIN".equals(role) && !"MEMBER".equals(role)) {
            throw new BizException(ResultCode.ROLE_NOT_ALLOWED);
        }
        FamilyMember target = memberMapper.findRole(targetUserId, TenantContext.getFamilyId());
        if (target == null) {
            throw new BizException(ResultCode.MEMBER_NOT_FOUND);
        }
        if ("OWNER".equals(target.getRole())) {
            throw new BizException(ResultCode.ROLE_NOT_ALLOWED.getCode(), "不能修改户主角色，请使用转让户主");
        }
        memberMapper.updateRole(target.getId(), role);
    }

    /**
     * 踢出成员。OWNER 可踢管理员/成员；ADMIN 只能踢普通成员；都不能踢自己和户主。
     */
    @Transactional
    public void removeMember(Long operatorId, Long targetUserId) {
        AccessGuard.requireManager();
        if (operatorId.equals(targetUserId)) {
            throw new BizException(ResultCode.CANNOT_REMOVE_SELF);
        }
        FamilyMember target = memberMapper.findRole(targetUserId, TenantContext.getFamilyId());
        if (target == null) {
            throw new BizException(ResultCode.MEMBER_NOT_FOUND);
        }
        if ("OWNER".equals(target.getRole())) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "不能踢出户主");
        }
        if ("ADMIN".equals(target.getRole()) && !AccessGuard.isOwner()) {
            throw new BizException(ResultCode.FORBIDDEN.getCode(), "只有户主能踢出管理员");
        }
        memberMapper.softDeleteById(target.getId());
        clearCurrentFamilyIfMatch(targetUserId, TenantContext.getFamilyId());
    }

    /**
     * 退出家庭。户主必须先转让户主；普通成员/管理员可直接退。
     * 返回刷新后的登录态（无当前家庭），前端直接换 JWT。
     */
    @Transactional
    public LoginResponse leave(Long userId) {
        Long familyId = AccessGuard.requireFamily();
        FamilyMember self = memberMapper.findRole(userId, familyId);
        if (self == null) {
            throw new BizException(ResultCode.FAMILY_NOT_JOINED);
        }
        if ("OWNER".equals(self.getRole())) {
            throw new BizException(ResultCode.OWNER_CANNOT_LEAVE);
        }
        memberMapper.softDeleteById(self.getId());
        clearCurrentFamilyIfMatch(userId, familyId);
        return authService.issueLoginResponse(userMapper.selectById(userId));
    }

    /** 修改自己在当前家庭的昵称（每个成员都可改自己的） */
    @Transactional
    public void updateMyNickname(Long userId, String nickname) {
        Long familyId = AccessGuard.requireFamily();
        if (nickname == null || nickname.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "昵称不能为空");
        }
        FamilyMember self = memberMapper.findRole(userId, familyId);
        if (self == null) {
            throw new BizException(ResultCode.FAMILY_NOT_JOINED);
        }
        memberMapper.updateNickname(self.getId(), nickname.trim());
    }

    /** 重置邀请码（仅户主）：旧邀请码立即失效 */
    @Transactional
    public String resetInviteCode() {
        AccessGuard.requireOwner();
        Long familyId = TenantContext.getFamilyId();
        String code = generateUniqueInviteCode();
        familyMapper.updateInviteCode(familyId, code);
        return code;
    }

    /**
     * 解散家庭（仅户主）：逻辑删除家庭与全部成员，清空所有人的 currentFamilyId。
     * 账本数据保留在库中（不物理删除），便于误操作后人工恢复。
     */
    @Transactional
    public void dissolve(Long userId) {
        AccessGuard.requireOwner();
        Long familyId = TenantContext.getFamilyId();
        // 先取所有成员，清空他们的当前家庭
        List<FamilyMember> members = memberMapper.selectList(new LambdaQueryWrapper<FamilyMember>()
                .eq(FamilyMember::getFamilyId, familyId));
        for (FamilyMember m : members) {
            SysUser u = userMapper.selectById(m.getUserId());
            if (u != null && familyId.equals(u.getCurrentFamilyId())) {
                u.setCurrentFamilyId(null);
                userMapper.updateById(u);
            }
        }
        // 逻辑删除全部家庭成员（绕过租户插件，按 family_id 限定）
        for (FamilyMember m : members) {
            memberMapper.softDeleteById(m.getId());
        }
        familyMapper.softDelete(familyId);
    }

    /**
     * 转让户主给指定成员。仅 OWNER 可操作，旧户主降为管理员。
     * 返回操作者刷新后的登录态（角色变为 ADMIN），前端直接换 JWT。
     */
    @Transactional
    public LoginResponse transferOwner(Long operatorId, Long newOwnerUserId) {
        AccessGuard.requireOwner();
        if (operatorId.equals(newOwnerUserId)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "户主已是当前用户");
        }
        Long familyId = TenantContext.getFamilyId();
        FamilyMember target = memberMapper.findRole(newOwnerUserId, familyId);
        if (target == null) {
            throw new BizException(ResultCode.MEMBER_NOT_FOUND);
        }
        FamilyMember self = memberMapper.findRole(operatorId, familyId);
        if (self != null) {
            memberMapper.updateRole(self.getId(), "ADMIN");
        }
        memberMapper.updateRole(target.getId(), "OWNER");
        familyMapper.updateOwner(familyId, newOwnerUserId);
        return authService.issueLoginResponse(userMapper.selectById(operatorId));
    }

    /** 我的家庭列表（跨租户），带当前所处标记 */
    public List<FamilySummaryVO> listMyFamilies(Long userId) {
        Long current = userMapper.selectById(userId).getCurrentFamilyId();
        List<FamilyMember> memberships = memberMapper.listByUserId(userId);
        return memberships.stream().map(m -> {
            Family f = familyMapper.findByIdIgnoreTenant(m.getFamilyId());
            if (f == null) {
                return null;
            }
            long cnt = memberMapper.countByFamily(f.getId());
            return new FamilySummaryVO(f.getId(), f.getName(), m.getRole(), roleName(m.getRole()),
                    (int) cnt, f.getId().equals(current));
        }).filter(java.util.Objects::nonNull).toList();
    }

    /**
     * 切换家庭：校验成员身份 → 更新 sys_user.current_family_id → 签发新 JWT。
     * 返回带 token 的 FamilyVO，前端替换会话即可。
     */
    @Transactional
    public FamilyVO switchFamily(Long userId, Long targetFamilyId) {
        FamilyMember member = memberMapper.findRole(userId, targetFamilyId);
        if (member == null) {
            throw new BizException(ResultCode.FAMILY_NOT_JOINED.getCode(), "你不是该家庭成员，无法切换");
        }
        Family family = familyMapper.findByIdIgnoreTenant(targetFamilyId);
        if (family == null) {
            throw new BizException(ResultCode.FAMILY_NOT_JOINED);
        }
        SysUser user = userMapper.selectById(userId);
        user.setCurrentFamilyId(targetFamilyId);
        userMapper.updateById(user);

        Long count = memberMapper.selectCount(new LambdaQueryWrapper<FamilyMember>()
                .eq(FamilyMember::getFamilyId, targetFamilyId));
        return toVo(family, count == null ? 1 : count.intValue(), authService.issueLoginResponse(user));
    }

    private void clearCurrentFamilyIfMatch(Long userId, Long familyId) {
        SysUser user = userMapper.selectById(userId);
        if (user != null && familyId.equals(user.getCurrentFamilyId())) {
            user.setCurrentFamilyId(null);
            userMapper.updateById(user);
        }
    }

    private FamilyVO toVo(Family family, int memberCount, LoginResponse session) {
        FamilyVO vo = new FamilyVO();
        vo.setId(family.getId());
        vo.setName(family.getName());
        vo.setInviteCode(family.getInviteCode());
        vo.setMemberCount(memberCount);
        vo.setCreatedAt(family.getCreatedAt());
        if (session != null) {
            vo.setToken(session.getToken());
            vo.setUserId(session.getUserId());
            vo.setUsername(session.getUsername());
            vo.setNickname(session.getNickname());
            vo.setRole(session.getRole());
        }
        return vo;
    }

    private String generateUniqueInviteCode() {
        for (int i = 0; i < 8; i++) {
            // 8 位增大暴力空间；字母数字排除易混淆字符由 hutool 默认集覆盖
            String code = RandomUtil.randomStringUpper(8);
            if (familyMapper.findByInviteCode(code) == null) {
                return code;
            }
        }
        throw new BizException(ResultCode.SERVER_ERROR.getCode(), "邀请码生成失败，请重试");
    }

    private String roleName(String role) {
        return switch (role) {
            case "OWNER" -> "户主";
            case "ADMIN" -> "管理员";
            default -> "成员";
        };
    }
}
