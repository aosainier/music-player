package com.example.firstspringboot.service;

import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.exception.CaptchaRequiredException;

import java.util.Map;

/**
 * 图形验证码：生成与校验（一次性使用，防机刷登录/发码）
 */
public interface CaptchaService {

    /** 生成验证码。首次获取时传入 null，换图成功后作废旧验证码。 */
    Map<String, String> generate(String previousCaptchaId);

    /**
     * 校验图形验证码（无论成败立即作废，防重放）
     *
     * @throws CaptchaRequiredException 缺少验证码编号或验证码内容
     * @throws BusinessException 验证码错误或已过期
     */
    void verify(String captchaId, String captchaCode);
}
