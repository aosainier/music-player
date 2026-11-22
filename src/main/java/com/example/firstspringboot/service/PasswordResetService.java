package com.example.firstspringboot.service;

/** 通过已绑定手机号找回密码。 */
public interface PasswordResetService {
    void sendCode(String phone, String captchaId, String captchaCode);
    String verifyCode(String phone, String code);
    Long resetPassword(String resetToken, String password);
}
