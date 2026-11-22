package com.example.firstspringboot;

import com.example.firstspringboot.common.LoginRedisScripts;
import com.example.firstspringboot.common.RateLimiter;
import com.example.firstspringboot.dto.LoginDTO;
import com.example.firstspringboot.dto.RegisterDTO;
import com.example.firstspringboot.service.CaptchaService;
import com.example.firstspringboot.service.impl.PhoneAuthServiceImpl;
import com.example.firstspringboot.service.impl.UserServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuthGuardTest {

    UserServiceImpl service;
    PhoneAuthServiceImpl phoneService;
    RedisTemplate<String, String> redis;
    CaptchaService captcha;
    ValueOperations<String, String> values;

    @BeforeEach
    void setup() {
        service = new UserServiceImpl();
        phoneService = new PhoneAuthServiceImpl();
        redis = mock(RedisTemplate.class);
        captcha = mock(CaptchaService.class);
        values = mock(ValueOperations.class);
        // 限流已收敛到 RateLimiter 组件，测试中装配同一套 Redis 桩
        RateLimiter limiter = new RateLimiter();
        ReflectionTestUtils.setField(limiter, "redisTemplate", redis);
        ReflectionTestUtils.setField(service, "rateLimiter", limiter);
        ReflectionTestUtils.setField(service, "redisTemplate", redis);
        ReflectionTestUtils.setField(service, "captchaService", captcha);
        ReflectionTestUtils.setField(phoneService, "rateLimiter", limiter);
        ReflectionTestUtils.setField(phoneService, "redisTemplate", redis);
        ReflectionTestUtils.setField(phoneService, "captchaService", captcha);
        when(redis.opsForValue()).thenReturn(values);
        when(redis.execute(eq(LoginRedisScripts.LOGIN_SOURCE_COOLDOWN_SCRIPT),
                anyList(), any(Object[].class))).thenReturn(0L);
        when(redis.execute(eq(LoginRedisScripts.RATE_LIMIT_SCRIPT), anyList(), any(Object[].class))).thenReturn(1L);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    @AfterEach
    void cleanup() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void rateLimitRejectsBeforeRegistrationCaptcha() {
        when(redis.execute(eq(LoginRedisScripts.RATE_LIMIT_SCRIPT), anyList(), any(Object[].class))).thenReturn(0L);
        assertThrows(RuntimeException.class, () -> service.register(new RegisterDTO()));
        verifyNoInteractions(captcha);
    }

    @Test
    void registrationRequiresCaptchaBeforeDatabase() {
        doThrow(new RuntimeException("captcha")).when(captcha).verify(null, null);
        assertEquals("captcha", assertThrows(RuntimeException.class, () -> service.register(new RegisterDTO())).getMessage());
    }

    @Test
    void passwordThirdFailureRequiresCaptchaBeforeDatabase() {
        when(redis.execute(eq(LoginRedisScripts.LOGIN_FAIL_CHECK_SCRIPT), anyList())).thenReturn(3L);
        doThrow(new RuntimeException("captcha")).when(captcha).verify(null, null);
        LoginDTO dto = new LoginDTO();
        dto.setUsername("test");
        dto.setPassword("wrong");
        assertEquals("captcha", assertThrows(RuntimeException.class, () -> service.login(dto)).getMessage());
    }

    @Test
    void phoneThirdFailureRequiresCaptchaBeforeCodeCheck() {
        when(values.get(anyString())).thenReturn("3");
        doThrow(new RuntimeException("captcha")).when(captcha).verify(null, null);
        assertEquals("captcha", assertThrows(RuntimeException.class,
                () -> phoneService.phoneLogin("13800138000", "123456", null, null)).getMessage());
    }

    @Test
    void sendingCodeRequiresCaptcha() {
        doThrow(new RuntimeException("captcha")).when(captcha).verify(null, null);
        assertEquals("captcha", assertThrows(RuntimeException.class,
                () -> phoneService.sendCode("13800138000", null, null)).getMessage());
        verify(values, never()).set(anyString(), anyString(), anyLong(), any());
    }
}
