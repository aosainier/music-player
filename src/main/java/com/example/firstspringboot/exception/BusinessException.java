package com.example.firstspringboot.exception;

import com.example.firstspringboot.common.Result;

/**
 * 可向用户展示的业务异常，前端通过业务错误码区分处理方式。
 */
public class BusinessException extends RuntimeException {

    /** 响应体中的业务错误码 */
    private final int code;

    public BusinessException(String message) {
        this(Result.CODE_ERROR, message);
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}
