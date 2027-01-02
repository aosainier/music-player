package com.example.firstspringboot.common;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Redis Key 常量集中定义，注释说明各业务前缀与过期语义。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class RedisKeyConstants {

    /** 滑动窗口限流 Key 前缀 */
    public static final String SLIDING_LIMIT = "sliding:v1:";

    /** 已发布歌词缓存 Key 前缀：lyric:published:v2:{songId}:{audioVersion} */
    public static final String PUBLISHED_LYRIC = "lyric:published:v2:";

    /**
     * 歌词任务入队限流 Key 前缀：sliding:v1:lyric:enqueue:ip:{ip}（滑动窗口）。
     * 匿名可触发 whisper 转写任务，按 IP 限制新增入队频率防止遍历歌曲刷 CPU。
     */
    public static final String LYRIC_ENQUEUE_LIMIT = SLIDING_LIMIT + "lyric:enqueue:ip:";

    /**
     * 图形验证码 Key 前缀：captcha:{captchaId}
     */
    public static final String CAPTCHA = "captcha:";

    /**
     * 短信验证码 Key 前缀：LOGIN_CODE:{phone}
     */
    public static final String LOGIN_CODE = "LOGIN_CODE:";

    /**
     * 发码频率限制 Key 前缀：code:limit:{phone}（60 秒窗口）
     */
    public static final String CODE_LIMIT = "code:limit:";

    /**
     * 发码日限额 Key 前缀：code:daily:{phone}（24 小时窗口）
     */
    public static final String CODE_DAILY = "code:daily:";

    /**
     * 短信验证码试错计数 Key 前缀：code:fail:{phone}（随验证码 5 分钟过期）
     */
    public static final String CODE_FAIL = "code:fail:";

    /**
     * 登录失败计数 Key 前缀：login:fail:{username}（15 分钟锁定窗口）
     */
    public static final String LOGIN_FAIL = "login:fail:";

    /**
     * IP 限流 Key 前缀：ip:limit:{ip}（60 秒窗口）
     */
    public static final String IP_LIMIT = "ip:limit:";

    /**
     * 密码登录来源冷却状态前缀，后接用户名与来源 IP 组合的摘要。
     */
    public static final String LOGIN_SOURCE = "login:source:v1:";

    /**
     * 登录会话快路径缓存 Key 前缀：session:cache:{userId}（短 TTL，只放行不否决）
     */
    public static final String SESSION_CACHE = "session:cache:";
}
