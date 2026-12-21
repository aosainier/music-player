package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.vo.LoginVO;
import com.example.firstspringboot.vo.RefreshTokenVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * 登录成功后统一装配 LoginVO：先校验账号状态再启动会话。
 * 密码登录与短信登录共用，保证两种入口返回的令牌结构一致。
 */
@Component
public class LoginVoBuilder {

    @Resource
    private AuthSessionService authSessionService;

    public LoginVO build(User user) {
        if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new BusinessException("账号不可用");
        }
        RefreshTokenVO tokens = authSessionService.start(user);
        LoginVO vo = new LoginVO();
        vo.setAccessToken(tokens.getAccessToken());
        vo.setRefreshToken(tokens.getRefreshToken());
        vo.setUserId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setRole(user.getRole() != null ? user.getRole() : UserRole.USER);
        return vo;
    }
}
