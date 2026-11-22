package com.example.firstspringboot.exception;

/**
 * 未授权异常（HTTP 401）
 *
 * 只用于 Refresh Token 等需要明确返回 401 的流程，
 * 普通业务异常仍抛 RuntimeException（保持原有返回格式）。
 */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
