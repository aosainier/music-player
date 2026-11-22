package com.example.firstspringboot.vo;

import lombok.Data;

@Data
public class RefreshTokenVO {

    /**
     * 新的 Access Token
     */
    private String accessToken;

    /**
     * 轮换出的新一代 Refresh Token（旧的一代随即作废，仅宽限期内可用）
     */
    private String refreshToken;
}
