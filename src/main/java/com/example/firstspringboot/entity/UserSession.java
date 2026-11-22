package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 用户会话实体类，每账号一份有效会话，所有时间均为 UTC 毫秒时间戳
 */
@Data
@TableName("user_session")
public class UserSession {

    /**
     * 用户ID（主键，由服务端显式赋值）
     */
    @TableId(type = IdType.INPUT)
    private Long userId;

    /**
     * 会话家族标识，每次登录重新生成，用于区分新旧登录
     */
    private String family;

    /**
     * 凭据版本（密码 SHA-256 摘要），密码变更后旧会话全部失效
     */
    private String credentialVersion;

    /**
     * 当前 access token 的 JTI
     */
    private String accessJti;

    /**
     * 当前 refresh token 的 JTI
     */
    private String refreshJti;

    /**
     * 上一代 refresh token 的 JTI，宽限期内重放直接返回当前代
     */
    private String previousRefreshJti;

    /**
     * 上一代 refresh token 的宽限截止时间（UTC 毫秒），空表示无宽限记录
     */
    private Long previousValidUntil;

    /**
     * 签发时间（UTC 毫秒）
     */
    private Long issuedAt;

    /**
     * access token 过期时间（UTC 毫秒）
     */
    private Long accessExpiresAt;

    /**
     * refresh token 过期时间（UTC 毫秒）
     */
    private Long refreshExpiresAt;
}
