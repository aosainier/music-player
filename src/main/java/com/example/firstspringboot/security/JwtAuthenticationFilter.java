package com.example.firstspringboot.security;

import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import jakarta.annotation.Resource;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Set;

/**
 * 从请求读取 Bearer access token，并委托会话服务校验。匹配的 Redis 会话快照可直接放行，
 * 未命中、不匹配或缓存读取失败时由会话服务查询数据库。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * 登录、注册和验证码等入口不依赖旧会话，刷新接口自行校验刷新令牌。
     * 其他允许匿名访问的接口仍可识别已登录用户。
     */
    private static final Set<String> SKIP_AUTH_PATHS = Set.of(
            "/password-reset/send-code",
            "/password-reset/verify",
            "/password-reset/confirm",
            "/user/login",
            "/user/register",
            "/user/phone-login",
            "/user/send-code",
            "/captcha",
            "/auth/refresh"
    );

    @Resource
    private AuthSessionService authSessionService;

    @Resource
    private AccountRoleCache accountRoleCache;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return SKIP_AUTH_PATHS.contains(request.getServletPath());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authorization = request.getHeader("Authorization");

        // 未携带访问令牌时，由 Spring Security 根据接口权限决定是否放行。
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorization.substring(BEARER_PREFIX.length());
        try {
            Long userId = authSessionService.authenticate(token);
            UserRole role = accountRoleCache.resolve(userId, requiresFreshRole(request));
            if (role == null) {
                throw new UnauthorizedException("账号不可用，请重新登录");
            }

            var authority = new SimpleGrantedAuthority("ROLE_" + role.name());
            var authentication = new UsernamePasswordAuthenticationToken(userId, null, List.of(authority));
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (UnauthorizedException e) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        } catch (DataAccessException e) {
            // 基础设施故障不能伪装成凭证失效，否则前端会清掉本来有效的会话。
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            return;
        }

        filterChain.doFilter(request, response);
    }

    /** 写请求和敏感接口实时查询角色，避免权限变更后继续使用旧角色。 */
    private static boolean requiresFreshRole(HttpServletRequest request) {
        String method = request.getMethod();
        String path = request.getServletPath();
        return !("GET".equals(method) || "HEAD".equals(method))
                || path.equals("/admin") || path.startsWith("/admin/")
                || path.equals("/creator") || path.startsWith("/creator/")
                || path.equals("/file") || path.startsWith("/file/");
    }
}
