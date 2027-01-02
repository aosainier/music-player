package com.example.firstspringboot.config;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Spring Security 装配：无状态 JWT 认证，JwtAuthenticationFilter 在
 * UsernamePasswordAuthenticationFilter 之前解析令牌。按路径白名单放行公开接口，
 * 其余请求要求登录，创作者与管理端接口按角色控制，方法级权限由
 * {@code @EnableMethodSecurity} 提供。
 *
 * <p>未认证或权限不足进入 Spring Security 时，由认证入口和权限拒绝处理器
 * 写回 JSON 403；JwtAuthenticationFilter 对无效令牌独立返回 401，
 * 会话基础设施故障时独立返回 503，均不经过上述 403 处理器。
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Resource
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    /**
     * 密码编码器，交由容器管理，业务层注入使用
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, ObjectMapper objectMapper,
            @Value("${management.server.port:-1}") int managementPort
    ) throws Exception {

        http
                .csrf(csrf -> csrf.disable())

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .exceptionHandling(errors -> errors
                        .accessDeniedHandler((request, response, exception) -> writeForbidden(response, objectMapper))
                        .authenticationEntryPoint((request, response, exception) -> writeForbidden(response, objectMapper))
                )

                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(request -> request.getLocalPort() == managementPort
                                && "GET".equals(request.getMethod())
                                && "/actuator/prometheus".equals(request.getRequestURI())).permitAll()
                        .requestMatchers(HttpMethod.POST, "/songs/*/lyric/refresh").authenticated()
                        .requestMatchers(HttpMethod.POST, "/play/report").permitAll()
                        .requestMatchers(HttpMethod.GET, "/ws/rooms").permitAll()
                        .requestMatchers(HttpMethod.GET, "/rank/list").permitAll()
                        .requestMatchers(HttpMethod.GET, "/recommendations/daily", "/recommendations/similar/*").permitAll()
                        .requestMatchers(HttpMethod.POST, "/creator/apply").authenticated()
                        .requestMatchers(HttpMethod.GET, "/creator/apply/status").authenticated()
                        .requestMatchers(HttpMethod.POST, "/report").authenticated()
                        .requestMatchers(HttpMethod.POST, "/file/upload").authenticated()
                        .requestMatchers(HttpMethod.POST, "/file/presign-audio").hasAnyRole("CREATOR", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/file/verify-audio").hasAnyRole("CREATOR", "ADMIN")
                        .requestMatchers("/creator/**").hasAnyRole("CREATOR", "ADMIN")
                        .requestMatchers("/admin/**").hasRole("ADMIN")

                        .requestMatchers(
                                "/user/login",
                                "/user/register",
                                "/user/send-code",
                                "/user/phone-login",
                                "/auth/refresh",
                                "/captcha",
                                "/password-reset/**",
                                "/uploads/**",
                                "/songs/**",
                                "/playlists/**"
                        ).permitAll()

                        .anyRequest().authenticated()
                )

                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }

    private void writeForbidden(HttpServletResponse response, ObjectMapper objectMapper) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), Result.forbidden());
    }
}
