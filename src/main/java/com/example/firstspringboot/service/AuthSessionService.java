package com.example.firstspringboot.service;

import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.vo.RefreshTokenVO;

/** 持久化登录会话的建立、校验、刷新和撤销。 */
public interface AuthSessionService {

    RefreshTokenVO start(User verifiedUser);

    Long authenticate(String token);

    RefreshTokenVO refresh(String token);

    void logout(Long userId, String accessToken);

    void revokeAll(Long userId);
}
