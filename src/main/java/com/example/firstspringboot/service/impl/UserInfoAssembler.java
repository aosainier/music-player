package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.vo.LoginVO;
import com.example.firstspringboot.vo.RefreshTokenVO;
import com.example.firstspringboot.vo.UserInfoVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/** 密码登录和短信登录共用会话创建与用户资料脱敏规则。 */
@Component
public class UserInfoAssembler {

    @Resource
    private AuthSessionService authSessionService;

    /** 验证账号状态，创建会话并组装登录结果。 */
    public LoginVO buildLogin(User user) {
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

    /** 组装个人资料，对绑定的手机和邮箱进行脱敏。 */
    public UserInfoVO buildUserInfo(User user) {
        UserInfoVO vo = new UserInfoVO();
        String email = user.getEmail();
        boolean emailBound = email != null && !email.isBlank();
        vo.setEmailBound(emailBound);
        String phone = user.getPhone();
        boolean phoneBound = phone != null && !phone.isBlank();
        vo.setPhoneBound(phoneBound);
        String normalizedPhone = phoneBound ? phone.trim() : "";
        vo.setMaskedPhone(!phoneBound ? null : normalizedPhone.length() >= 7
                ? normalizedPhone.substring(0, 3) + "****" + normalizedPhone.substring(normalizedPhone.length() - 4)
                : "****");
        vo.setMaskedEmail(emailBound ? maskEmail(email.trim()) : null);
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setBirthday(user.getBirthday());
        vo.setGender(user.getGender());
        vo.setProvince(user.getProvince());
        vo.setCity(user.getCity());
        vo.setSignature(user.getSignature());
        vo.setRole(user.getRole() != null ? user.getRole() : UserRole.USER);
        return vo;
    }

    /**
     * 将邮箱脱敏后用于账号设置页展示
     */
    private String maskEmail(String email) {
        int at = email.lastIndexOf('@');
        if (at <= 0 || at == email.length() - 1) {
            return "***";
        }
        // 只保留本地部分首字符；单字符邮箱也不暴露完整本地部分。
        String prefix = at > 1 ? email.substring(0, 1) : "";
        return prefix + "***" + email.substring(at);
    }
}
