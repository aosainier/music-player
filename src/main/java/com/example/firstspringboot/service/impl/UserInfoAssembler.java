package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.vo.UserInfoVO;
import org.springframework.stereotype.Component;

/**
 * 装配设置页/资料接口的 UserInfoVO：绑定状态布尔、手机号与邮箱脱敏。
 * 用户信息与手机绑定共用，保证脱敏规则全站一致。
 */
@Component
public class UserInfoAssembler {

    public UserInfoVO from(User user) {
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
