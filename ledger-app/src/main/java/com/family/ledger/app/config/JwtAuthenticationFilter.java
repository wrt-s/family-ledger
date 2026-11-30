package com.family.ledger.app.config;

import com.family.ledger.app.family.entity.FamilyMember;
import com.family.ledger.app.family.mapper.FamilyMemberMapper;
import com.family.ledger.common.JwtTokenProvider;
import com.family.ledger.common.TenantContext;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * JWT 过滤器：解析 token → 校验实时成员关系 → 写入 TenantContext → 放行 → 清理 ThreadLocal。
 * 关键在于 finally 中必须 clear，否则线程池复用会导致用户 A 的上下文串到用户 B。
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final FamilyMemberMapper memberMapper;

    /** 白名单路径：登录注册与文档，不校验 token */
    private static final String[] WHITE_LIST = {
            "/api/auth/", "/api/public/avatars", "/swagger-ui", "/v3/api-docs"
    };

    /** 前端静态资源：公开访问，即使带着过期 token 也不应被拦成 JSON 错误 */
    private static final String[] STATIC_PATHS = {
            "/", "/index.html", "/favicon.ico", "/css/", "/js/", "/img/", "/assets/"
    };

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (isWhite(path)) {
            chain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");
        String token = null;
        if (header != null && header.startsWith("Bearer ")) {
            token = header.substring(7);
        } else {
            // 文件下载场景（window.open 无法带 header）：允许 URL 参数传 token
            String queryToken = request.getParameter("token");
            if (queryToken != null && !queryToken.isBlank()) {
                token = queryToken;
            }
        }
        try {
            if (token != null) {
                Claims claims = jwtTokenProvider.parse(token);
                Number uidNum = claims.get("uid", Number.class);
                if (uidNum == null) {
                    throw new JwtException("missing uid");
                }
                Long uid = uidNum.longValue();
                Number fidNum = claims.get("fid", Number.class);
                Long fid = fidNum == null ? null : fidNum.longValue();
                String role = claims.get("role", String.class);

                // 实时校验成员：被移出家庭后旧 token 不得再带有效 fid
                if (fid != null) {
                    FamilyMember member = memberMapper.findRole(uid, fid);
                    if (member == null) {
                        fid = null;
                        role = null;
                    } else {
                        role = member.getRole();
                    }
                }

                TenantContext.set(fid, uid, role);

                String userName = claims.get("username", String.class);
                var auth = new UsernamePasswordAuthenticationToken(
                        userName == null ? String.valueOf(uid) : userName, null,
                        List.of(new SimpleGrantedAuthority("ROLE_USER")));
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
            chain.doFilter(request, response);
        } catch (JwtException | IllegalArgumentException | NullPointerException e) {
            response.setStatus(200);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"code\":2001,\"message\":\"未登录或登录已过期\"}");
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private boolean isWhite(String path) {
        for (String p : WHITE_LIST) {
            if (path.contains(p)) {
                return true;
            }
        }
        for (String p : STATIC_PATHS) {
            if ("/".equals(p) ? "/".equals(path) : path.startsWith(p)) {
                return true;
            }
        }
        return false;
    }
}
