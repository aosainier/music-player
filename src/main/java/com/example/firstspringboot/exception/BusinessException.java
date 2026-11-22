package com.example.firstspringboot.exception;

import com.example.firstspringboot.common.Result;

/** 可展示的业务错误，状态码与提示文案分离。 */
public class BusinessException extends RuntimeException {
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
