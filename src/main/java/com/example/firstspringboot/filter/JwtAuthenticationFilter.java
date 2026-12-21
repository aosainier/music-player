package com.example.firstspringboot.filter;

import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.exception.UnauthorizedException;
import org.springframework.dao.DataAccessException;
import jakarta.annotation.Resource;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * 从请求读取 Bearer access token，并委托会话服务校验。匹配的 Redis 会话快照可直接放行，
 * 未命中、不匹配或缓存读取失败时由会话服务查询数据库。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    @Resource
    private AuthSessionService authSessionService;
    @Resource
    private UserMapper userMapper;
    @Autowired(required = false)
    private AccountRoleCache accountRoleCache;

    /** 登录和发码入口不依赖旧会话，刷新接口自行验证请求体里的 refreshToken。 */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return "/password-reset/send-code".equals(path)
                || "/password-reset/verify".equals(path)
                || "/password-reset/confirm".equals(path)
                || "/user/login".equals(path)
                || "/user/register".equals(path)
                || "/user/phone-login".equals(path)
                || "/user/send-code".equals(path)
                || "/captcha".equals(path)
                || "/auth/refresh".equals(path);
    }

    /**
     * 处理JWT认证
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String authorization = request.getHeader("Authorization");

        // 没有Token时继续执行，由Spring Security判断是否需要登录
        if (authorization == null
                || !authorization.startsWith("Bearer ")) {

            filterChain.doFilter(request, response);
            return;
        }

        String token = authorization.substring(7);

        try {
            Long userId = authSessionService.authenticate(token);
            UserRole role = accountRoleCache == null
                    ? userMapper.selectActiveRole(userId)
                    : accountRoleCache.resolve(userId, requiresFreshRole(request));
            if (role == null) {
                throw new UnauthorizedException("账号不可用，请重新登录");
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            userId,
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
                    );

            SecurityContextHolder
                    .getContext()
                    .setAuthentication(authentication);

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

    private static boolean requiresFreshRole(HttpServletRequest request) {
        String method = request.getMethod();
        String path = request.getServletPath();
        return !("GET".equals(method) || "HEAD".equals(method))
                || path.equals("/admin") || path.startsWith("/admin/")
                || path.equals("/creator") || path.startsWith("/creator/")
                || path.equals("/file") || path.startsWith("/file/");
    }
}
