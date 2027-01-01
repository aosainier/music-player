package com.example.firstspringboot.exception;

import com.example.firstspringboot.common.Result;

/**
 * 当前操作需要图形验证码，前端根据业务码 460 展示或刷新验证码。
 */
public class CaptchaRequiredException extends BusinessException {

    public CaptchaRequiredException(String message) {
        super(Result.CODE_CAPTCHA_REQUIRED, message);
    }
}
