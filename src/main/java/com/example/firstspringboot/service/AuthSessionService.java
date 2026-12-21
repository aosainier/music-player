package com.example.firstspringboot.service;

import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.vo.RefreshTokenVO;

/** 持久化登录会话的建立、校验、刷新和撤销。 */
public interface AuthSessionService {

    RefreshTokenVO start(User verifiedUser);

    /** 校验 access token，成功时返回所属用户的 ID。 */
    Long authenticate(String token);

    /**
     * 校验 refresh token 并返回当前会话的 access token 和 refresh token。
     * 使用当前代刷新令牌会轮换令牌对，上代刷新令牌在宽限期内可取得已轮换的令牌对。
     */
    RefreshTokenVO refresh(String token);

    void logout(Long userId, String accessToken);

    void revokeAll(Long userId);
}
