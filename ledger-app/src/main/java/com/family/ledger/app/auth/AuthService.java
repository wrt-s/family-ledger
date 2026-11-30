package com.family.ledger.app.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.family.ledger.api.auth.LoginRequest;
import com.family.ledger.api.auth.LoginResponse;
import com.family.ledger.api.auth.RegisterRequest;
import com.family.ledger.app.auth.entity.SysUser;
import com.family.ledger.app.auth.mapper.SysUserMapper;
import com.family.ledger.app.family.entity.FamilyMember;
import com.family.ledger.app.family.mapper.FamilyMemberMapper;
import com.family.ledger.common.BizException;
import com.family.ledger.common.JwtTokenProvider;
import com.family.ledger.common.ResultCode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 认证服务。
 * 数据流：注册 → BCrypt 加密入库；登录 → 校验密码 → 读当前家庭 → 签发 JWT。
 * JWT 中携带 familyId，后续所有请求由此确定数据隔离边界。
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final SysUserMapper userMapper;
    private final FamilyMemberMapper memberMapper;
    private final JwtTokenProvider jwtTokenProvider;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Transactional
    public Long register(RegisterRequest req) {
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, req.getUsername()));
        if (exists != null && exists > 0) {
            throw new BizException(ResultCode.USER_EXISTS);
        }
        SysUser user = new SysUser();
        user.setUsername(req.getUsername());
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setNickname(req.getNickname() == null ? req.getUsername() : req.getNickname());
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        user.setDeleted(0);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new BizException(ResultCode.USER_EXISTS);
        }
        return user.getId();
    }

    public LoginResponse login(LoginRequest req) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, req.getUsername())
                .eq(SysUser::getDeleted, 0));
        if (user == null || !passwordEncoder.matches(req.getPassword(), user.getPasswordHash())) {
            throw new BizException(ResultCode.LOGIN_FAILED);
        }
        return issueLoginResponse(user);
    }

    /**
     * 按当前用户与有效成员关系签发会话。
     * 若 currentFamilyId 已无成员行，token 中不带 fid，避免越权访问旧家庭。
     */
    public LoginResponse issueLoginResponse(SysUser user) {
        Long familyId = user.getCurrentFamilyId();
        String role = "MEMBER";
        if (familyId != null) {
            FamilyMember member = memberMapper.findRole(user.getId(), familyId);
            if (member != null) {
                role = member.getRole();
            } else {
                familyId = null;
            }
        }
        String token = jwtTokenProvider.createToken(user.getId(), familyId, role, user.getUsername());
        return new LoginResponse(token, user.getId(), user.getUsername(), user.getNickname(), familyId, role, user.getAvatar());
    }
}
