package com.example.firstspringboot.common;

import lombok.Data;

/**
 * 统一返回结果
 *
 * code 错误码约定（前端可按码做定向处理，success 布尔保留供简单判断）：
 * 0   成功
 * 400 参数错误（校验失败、路径参数非法）
 * 401 未授权（未登录 / token 失效）
 * 403 权限不足
 * 460 需要填写或刷新图形验证码
 * 461 图形验证码错误或过期
 * 462 用户名或密码错误
 * 463 短信验证码错误或试错次数耗尽
 * 464 短信验证码过期
 * 500 业务拒绝或服务端异常（结合 HTTP 状态区分）
 *
 * @param <T> 返回数据类型
 */
@Data
public class Result<T> {

    /** 错误码：成功 */
    public static final int CODE_SUCCESS = 0;
    /** 错误码：参数错误 */
    public static final int CODE_BAD_REQUEST = 400;
    /** 错误码：未授权 */
    public static final int CODE_UNAUTHORIZED = 401;
    public static final int CODE_FORBIDDEN = 403;
    /** 错误码：需要填写或刷新图形验证码 */
    public static final int CODE_CAPTCHA_REQUIRED = 460;
    public static final int CODE_CAPTCHA_INVALID = 461;
    public static final int CODE_PASSWORD_INVALID = 462;
    public static final int CODE_SMS_INVALID = 463;
    public static final int CODE_SMS_EXPIRED = 464;
    /** 错误码：业务失败或服务端异常 */
    public static final int CODE_ERROR = 500;

    /**
     * 错误码，0 表示成功
     */
    private int code;

    /**
     * 是否成功
     */
    private boolean success;

    /**
     * 返回消息
     */
    private String message;

    /**
     * 返回数据
     */
    private T data;

    /**
     * 构造方法
     */
    private Result(
            int code,
            boolean success,
            String message,
            T data
    ) {
        this.code = code;
        this.success = success;
        this.message = message;
        this.data = data;
    }

    /**
     * 成功返回（无数据）
     *
     * 例如：
     * 注册成功
     */
    public static <T> Result<T> success() {
        return new Result<>(
                CODE_SUCCESS,
                true,
                "操作成功",
                null
        );
    }

    /**
     * 成功返回（带数据）
     *
     * 例如：
     * 登录返回用户信息
     */
    public static <T> Result<T> success(T data) {
        return new Result<>(
                CODE_SUCCESS,
                true,
                "操作成功",
                data
        );
    }

    /**
     * 使用通用业务错误码 500 返回失败，例如邮箱绑定申请已失效。
     */
    public static <T> Result<T> error(String message) {
        return error(CODE_ERROR, message);
    }

    public static Result<Void> forbidden() {
        return error(CODE_FORBIDDEN, "权限不足，无法执行此操作");
    }

    /**
     * 失败返回（指定错误码）
     *
     * 例如：
     * error(Result.CODE_UNAUTHORIZED, "登录已过期")
     */
    public static <T> Result<T> error(int code, String message) {
        return new Result<>(
                code,
                false,
                message,
                null
        );
    }
}
