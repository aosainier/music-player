package com.example.firstspringboot.security;

import com.example.firstspringboot.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录用户上下文
 */
public class LoginUserContext {

    private LoginUserContext() {
    }

    /**
     * 获取当前登录用户ID
     *
     * @return 当前用户ID，未登录返回 null
     */
    public static Long getUserId() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null) {
            return null;
        }

        Object principal = authentication.getPrincipal();

        if (principal == null || "anonymousUser".equals(principal)) {
            return null;
        }

        return Long.valueOf(principal.toString());
    }

    /**
     * 获取当前登录用户ID，未登录抛 {@link UnauthorizedException}。
     * 供各业务层统一使用，替代各自重复的 requireLogin 私有方法。
     *
     * @param message 未登录时的业务提示文案（各入口文案不同，如“请先登录”“请登录后操作”）
     * @return 当前用户ID
     */
    public static Long requireLoginId(String message) {
        Long userId = getUserId();
        if (userId == null) {
            throw new UnauthorizedException(message);
        }
        return userId;
    }
}