package com.example.firstspringboot.common;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 认证风控阈值唯一定义处：密码登录与手机登录共用，避免多处内联数值漂移。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuthConstants {

    /** 同一来源对同一账号每累计失败 5 次进入来源冷却。 */
    public static final int SOURCE_FAIL_COOLDOWN_THRESHOLD = 5;

    /** 已失败 3 次后，下一次验证凭据前要求图形验证码。 */
    public static final int CAPTCHA_REQUIRED_THRESHOLD = 3;

    /** 短信验证码试错作废阈值：错满 5 次验证码作废，必须重新获取。 */
    public static final int CODE_FAIL_INVALIDATE_THRESHOLD = 5;
}
