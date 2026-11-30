package com.family.ledger.common;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT 签发与解析。密钥从配置注入，生产环境务必通过环境变量覆盖。
 */
public class JwtTokenProvider {

    private final SecretKey key;
    private final long expireMillis;

    public JwtTokenProvider(String secret, long expireMillis) {
        this.key = Keys.hmacShaKeyFor(
                secret.length() >= 32
                        ? secret.getBytes(StandardCharsets.UTF_8)
                        : Decoders.BASE64.decode(secret)
        );
        this.expireMillis = expireMillis;
    }

    public String createToken(Long userId, Long familyId, String role, String username) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("uid", userId);
        claims.put("fid", familyId);
        claims.put("role", role);
        claims.put("username", username);
        return Jwts.builder()
                .claims(claims)
                .subject(String.valueOf(userId))
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expireMillis))
                .signWith(key)
                .compact();
    }

    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long getExpireMillis() {
        return expireMillis;
    }
}
