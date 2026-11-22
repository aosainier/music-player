package com.example.firstspringboot.common;

/**
 * 手机号格式校验的唯一定义处：登录发码、短信登录、手机绑定、密码重置共用，
 * 避免多处正则漂移。
 */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /** 中国大陆手机号：1 开头，第二位 3-9，共 11 位。 */
    public static final String MOBILE_PATTERN = "^1[3-9]\\d{9}$";

    public static boolean isValid(String phone) {
        return phone != null && phone.matches(MOBILE_PATTERN);
    }
}
