package com.example.firstspringboot.exception;

/**
 * 身份认证失败（HTTP 401），包括未登录、会话失效和令牌刷新失败。
 */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
