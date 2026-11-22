package com.example.firstspringboot.exception;

/** 前端收到业务码 460 后展示或刷新图形验证码。 */
public class CaptchaRequiredException extends RuntimeException {
    public CaptchaRequiredException(String message) { super(message); }
}
