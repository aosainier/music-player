package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.UserRole;
import lombok.Data;
import lombok.ToString;

/**
 * 登录成功后返回的令牌和用户信息
 */
@Data
public class LoginVO {

    /**
     * Access Token（业务接口调用凭证，有效期见 jwt.access-minutes 配置）
     */
    @ToString.Exclude
    private String accessToken;

    /**
     * Refresh Token（只用于静默刷新，有效期见 jwt.refresh-days 配置）
     */
    @ToString.Exclude
    private String refreshToken;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 用户名
     */
    private String username;

    /**
     * 昵称
     */
    private String nickname;

    /**
     * 头像
     */
    private String avatar;

    /**
     * 账号角色（USER / CREATOR / ADMIN）
     */
    private UserRole role;
}
