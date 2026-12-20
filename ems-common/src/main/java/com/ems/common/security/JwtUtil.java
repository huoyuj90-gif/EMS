package com.ems.common.security;

import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * JWT 签发与解析（HMAC-SHA256，无状态，不维护黑名单）。
 * 载荷：sub(userId) / username / role / deptId / isSupervisor / exp。
 */
public class JwtUtil {

    private static final String CLAIM_USERNAME = "username";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_DEPT_ID = "deptId";
    private static final String CLAIM_SUPERVISOR = "isSupervisor";
    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final Duration ttl;

    public JwtUtil(String secret, Duration ttl) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("ems.jwt.secret 至少需要 " + MIN_SECRET_BYTES + " 字节（HS256 要求）");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.ttl = ttl;
    }

    public String issue(LoginUser user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(user.userId()))
                .claim(CLAIM_USERNAME, user.username())
                .claim(CLAIM_ROLE, user.role().name())
                .claim(CLAIM_DEPT_ID, user.deptId())
                .claim(CLAIM_SUPERVISOR, user.supervisor())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key)
                .compact();
    }

    public LoginUser parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            Long userId = Long.valueOf(claims.getSubject());
            String username = claims.get(CLAIM_USERNAME, String.class);
            Role role = Role.fromCode(claims.get(CLAIM_ROLE, String.class));
            Number deptIdClaim = claims.get(CLAIM_DEPT_ID, Number.class);
            Long deptId = deptIdClaim == null ? null : deptIdClaim.longValue();
            boolean supervisor = Boolean.TRUE.equals(claims.get(CLAIM_SUPERVISOR, Boolean.class));
            return new LoginUser(userId, username, role, deptId, supervisor);
        } catch (ExpiredJwtException ex) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录凭证无效");
        }
    }
}
