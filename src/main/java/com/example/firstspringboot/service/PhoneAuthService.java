package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.LoginVO;
import com.example.firstspringboot.vo.UserInfoVO;

/**
 * 手机号/短信验证码业务：登录发码、短信登录（首次自动注册）、手机号绑定。
 * 从 UserService 拆分而来，与密码账号域分离；HTTP 接口路径与响应结构不变。
 */
public interface PhoneAuthService {

    /** 发送短信登录验证码（图形验证码 + 双层频率限制后生成 6 位码）。 */
    void sendCode(String phone, String captchaId, String captchaCode);

    /** 短信验证码登录；手机号首次登录自动注册。 */
    LoginVO phoneLogin(String phone, String code, String captchaId, String captchaCode);

    /** 发送手机号绑定验证码（需当前密码二次确认）。 */
    void sendPhoneBindCode(String phone, String currentPassword, String captchaId, String captchaCode);

    /** 校验绑定验证码并完成手机号绑定，返回最新用户信息。 */
    UserInfoVO bindPhone(String phone, String code);
}
