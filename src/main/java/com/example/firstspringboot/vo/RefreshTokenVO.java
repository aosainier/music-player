package com.example.firstspringboot.vo;

import lombok.Data;
import lombok.ToString;

/**
 * 访问令牌与刷新令牌的轮换结果
 */
@Data
public class RefreshTokenVO {

    /**
     * 新的 Access Token
     */
    @ToString.Exclude
    private String accessToken;

    /**
     * 轮换出的新一代 Refresh Token（旧的一代随即作废，仅宽限期内可用）
     */
    @ToString.Exclude
    private String refreshToken;
}
