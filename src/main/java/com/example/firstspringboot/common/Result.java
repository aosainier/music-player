package com.example.firstspringboot.common;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 统一返回结果
 *
 * @param <T> 返回数据类型
 */
@Data
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Result<T> {

    /** 错误码：成功 */
    public static final int CODE_SUCCESS = 0;

    /** 错误码：参数错误（校验失败、路径参数非法） */
    public static final int CODE_BAD_REQUEST = 400;

    /** 错误码：未授权（未登录 / token 失效） */
    public static final int CODE_UNAUTHORIZED = 401;

    /** 错误码：权限不足 */
    public static final int CODE_FORBIDDEN = 403;

    /** 错误码：需要填写或刷新图形验证码 */
    public static final int CODE_CAPTCHA_REQUIRED = 460;

    /** 错误码：图形验证码错误或过期 */
    public static final int CODE_CAPTCHA_INVALID = 461;

    /** 错误码：用户名或密码错误 */
    public static final int CODE_PASSWORD_INVALID = 462;

    /** 错误码：短信验证码错误或试错次数耗尽 */
    public static final int CODE_SMS_INVALID = 463;

    /** 错误码：短信验证码过期 */
    public static final int CODE_SMS_EXPIRED = 464;

    /** 错误码：业务拒绝或服务端异常（结合 HTTP 状态区分） */
    public static final int CODE_ERROR = 500;

    /** 业务错误码，0 表示成功，其余取值含义见各错误码常量说明 */
    private int code;

    /** 是否成功 */
    private boolean success;

    /** 返回消息 */
    private String message;

    /** 返回数据 */
    private T data;

    /** 成功返回（无数据）。 */
    public static <T> Result<T> success() {
        return success(null);
    }

    /** 成功返回（带数据）。 */
    public static <T> Result<T> success(T data) {
        return new Result<>(CODE_SUCCESS, true, "操作成功", data);
    }

    /** 使用通用业务错误码 500 返回失败，例如邮箱绑定申请已失效。 */
    public static <T> Result<T> error(String message) {
        return error(CODE_ERROR, message);
    }

    /** 使用权限不足错误码 403 返回失败。 */
    public static Result<Void> forbidden() {
        return error(CODE_FORBIDDEN, "权限不足，无法执行此操作");
    }

    /** 失败返回（指定错误码）。 */
    public static <T> Result<T> error(int code, String message) {
        return new Result<>(code, false, message, null);
    }
}
