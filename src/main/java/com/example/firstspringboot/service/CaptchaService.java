package com.example.firstspringboot.service;

import java.util.Map;

/**
 * 图形验证码：生成与校验（一次性使用，防机刷登录/发码）
 */
public interface CaptchaService {

    /**
     * 生成图形验证码
     *
     * @return {captchaId, image(base64 dataURL)}，有效期 120 秒
     */
    default Map<String, String> generate() {
        return generate(null);
    }

    /** 换图时传入旧 ID，新图生成成功后作废旧图；同样受获取频率限制。 */
    Map<String, String> generate(String previousCaptchaId);

    /**
     * 校验图形验证码（无论成败立即作废，防重放）
     *
     * @throws CaptchaRequiredException 缺少验证码、验证码错误或已过期
     */
    void verify(String captchaId, String captchaCode);
}
