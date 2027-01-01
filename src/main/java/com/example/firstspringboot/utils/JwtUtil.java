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
    private JwtProperties jwtProperties;

    /**
     * 根据会话服务传入的 jti、iat 和 exp 签发或重建令牌。同一会话轮换时沿用 family。
     * 上代刷新令牌在宽限期内可取得当前令牌对。同一会话中尚未过期的旧刷新令牌若不在宽限范围内，
     * 会在刷新流程中触发会话撤销。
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
                jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8)
        );
    }
}
