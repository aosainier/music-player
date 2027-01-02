package com.example.firstspringboot.common;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;

/**
 * 登录相关脚本的集中加载入口；定义脚本对象不会执行 Redis 命令。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class LoginRedisScripts {

    public static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT =
            load("lua/login/sliding-window.lua");

    public static final DefaultRedisScript<Long> LOGIN_FAIL_SCRIPT =
            load("lua/login/increment-fail-count.lua");

    public static final DefaultRedisScript<Long> LOGIN_FAIL_CHECK_SCRIPT =
            load("lua/login/check-fail-state.lua");

    public static final DefaultRedisScript<Long> PHONE_BIND_VERIFY_SCRIPT =
            load("lua/login/verify-phone-bind-code.lua");

    public static final DefaultRedisScript<Long> LOGIN_SOURCE_COOLDOWN_SCRIPT =
            load("lua/login/source-cooldown.lua");

    private static DefaultRedisScript<Long> load(String classpath) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        // 使用 classpath 资源，兼容打包后的 JAR，不依赖本机绝对路径。
        script.setLocation(new ClassPathResource(classpath));
        script.setResultType(Long.class);
        return script;
    }
}
