package com.example.firstspringboot.utils;

import com.example.firstspringboot.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    @Resource
    private JwtProperties props;

    /**
     * 从持久化会话重建相同令牌，使上一代令牌的并发重试取得相同结果。
     * jti/iat/exp 均由会话服务传入（同一会话轮换出的所有令牌同 family，
     * 任一旧 token 被重放即可定位并撤销整个会话）。
     */
    public String createSessionToken(Long userId, String type, String family, String jti,
                                     long issuedAt, long expiresAt) {
        return Jwts.builder()
                .claim("userId", userId)
                .claim("type", type)
                .claim("family", family)
                .id(jti)
                .issuedAt(new Date(issuedAt))
                .expiration(new Date(expiresAt))
                .signWith(getSecretKey())
                .compact();
    }

    /**
     * 解析 JWT Claims（验签，过期自动抛异常）
     */
    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSecretKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 获取 JWT 密钥
     */
    private SecretKey getSecretKey() {

        return Keys.hmacShaKeyFor(
                props.getSecret().getBytes(StandardCharsets.UTF_8)
        );
    }
}
