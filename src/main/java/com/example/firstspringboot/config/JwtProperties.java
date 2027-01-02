package com.example.firstspringboot.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * JWT 配置，对应 application.yml 里的 jwt 节点。
 * 密钥不入库不进代码，生产环境通过环境变量覆盖（JWT_SECRET / jwt.secret）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /** HS256 签名密钥，长度不得少于 32 字节 */
    private String secret;

    /** Access Token 有效期（分钟），默认 30 */
    private long accessMinutes = 30;

    /** Refresh Token 有效期（天），默认 7 */
    private long refreshDays = 7;

    /** 上一代刷新令牌的并发重试宽限期（秒）。 */
    private long refreshGraceSeconds = 30;
}
