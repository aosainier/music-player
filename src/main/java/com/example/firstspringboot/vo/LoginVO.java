package com.example.firstspringboot.vo;

import lombok.Data;

@Data
public class LoginVO {

    /**
     * Access Token（业务接口调用凭证，有效期见 jwt.access-minutes 配置）
     */
    private String accessToken;

    /**
     * Refresh Token（只用于静默刷新，有效期见 jwt.refresh-days 配置）
     */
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
}