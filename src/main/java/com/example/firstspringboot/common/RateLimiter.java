package com.example.firstspringboot.common;

import com.example.firstspringboot.exception.BusinessException;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

import static com.example.firstspringboot.common.LoginRedisScripts.RATE_LIMIT_SCRIPT;

/**
 * 滑动窗口限流统一入口：登录、发码、绑定、验证码、密码重置等所有场景
 * 共享同一 Lua 脚本与 key 前缀约定，避免各业务自行包装导致行为漂移。
 *
 * <p>语义约定（与原先安全主路径一致）：
 * <ul>
 *   <li>脚本无返回视为 Redis 基础设施故障，抛 {@link IllegalStateException}
 *       由全局处理器兜底，不伪装成“请求过于频繁”误导用户；</li>
 *   <li>超出额度抛 {@link BusinessException}（HTTP 200 + 业务码），前端按业务码提示。</li>
 * </ul>
 */
@Component
public class RateLimiter {

    @Resource
    private RedisTemplate<String, String> redisTemplate;

    /**
     * 滑动窗口限流：原子清理旧记录、检查额度并记录通过的请求。
     *
     * @param key      业务 key（不含前缀，实际存储为 sliding:v1:{key}），需全局唯一
     * @param limit    窗口内允许的最大次数
     * @param window   窗口时长
     * @param message  超限时的用户提示文案
     */
    public void check(String key, int limit, Duration window, String message) {
        check(key, limit, window.toMillis(), message);
    }

    public void check(String key, int limit, long windowMillis, String message) {
        if (limit <= 0 || windowMillis <= 0) {
            throw new IllegalArgumentException("限流次数和窗口时间必须大于 0");
        }
        // 使用统一前缀，避免和旧的字符串计数 key 冲突
        String slidingKey = "sliding:v1:" + key;
        // 每次请求生成一个独立标识，避免同毫秒请求互相覆盖
        String member = UUID.randomUUID().toString();

        Long allowed = redisTemplate.execute(
                RATE_LIMIT_SCRIPT,
                Collections.singletonList(slidingKey),
                String.valueOf(windowMillis),
                String.valueOf(limit),
                member
        );

        if (allowed == null) {
            throw new IllegalStateException("限流脚本未返回结果");
        }

        if (allowed == 0L) {
            throw new BusinessException(message);
        }
    }
}
