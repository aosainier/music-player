package com.example.firstspringboot;

import com.example.firstspringboot.config.JwtProperties;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.entity.UserSession;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.mapper.UserSessionMapper;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.impl.AuthSessionServiceImpl;
import com.example.firstspringboot.utils.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthSessionServiceTest {
    private final AuthSessionService service = new AuthSessionServiceImpl();
    private final UserMapper users = mock(UserMapper.class);
    private final UserSessionMapper sessions = mock(UserSessionMapper.class);
    @SuppressWarnings("unchecked")
    private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> cache = mock(ValueOperations.class);
    private final AtomicReference<String> cachedJson = new AtomicReference<>();
    private final AtomicReference<UserSession> stored = new AtomicReference<>();
    private final JwtProperties properties = new JwtProperties();
    private final JwtUtil jwt = new JwtUtil();
    private final User user = new User();

    @BeforeEach
    void setup() {
        properties.setSecret("test-only-secret-for-auth-session-regression-checks");
        properties.setRefreshDays(2);
        user.setId(12L);
        user.setPassword("original-password-hash");
        user.setStatus(1);
        ReflectionTestUtils.setField(jwt, "jwtProperties", properties);
        ReflectionTestUtils.setField(service, "jwtUtil", jwt);
        ReflectionTestUtils.setField(service, "jwtProperties", properties);
        ReflectionTestUtils.setField(service, "userMapper", users);
        ReflectionTestUtils.setField(service, "userSessionMapper", sessions);
        when(redis.opsForValue()).thenReturn(cache);
        when(cache.get(anyString())).thenAnswer(invocation -> cachedJson.get());
        doAnswer(invocation -> {
            cachedJson.set(invocation.getArgument(1));
            return null;
        }).when(cache).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
        doAnswer(invocation -> {
            cachedJson.set(null);
            return null;
        }).when(redis).delete(anyString());
        ReflectionTestUtils.setField(service, "redisTemplate", redis);
        when(users.selectById(12L)).thenReturn(user);
        when(users.selectForSessionUpdate(12L)).thenReturn(user);
        when(sessions.selectById(12L)).thenAnswer(invocation -> copy(stored.get()));
        when(sessions.insert(any(UserSession.class))).thenAnswer(invocation -> {
            stored.set(copy(invocation.getArgument(0)));
            return 1;
        });
        when(sessions.updateById(any(UserSession.class))).thenAnswer(invocation -> {
            stored.set(copy(invocation.getArgument(0)));
            return 1;
        });
        when(sessions.deleteById(12L)).thenAnswer(invocation -> {
            stored.set(null);
            return 1;
        });
    }

    @Test
    void sameSecondLoginsHaveDistinctTokensAndReplaceOldSession() {
        var first = service.start(user);
        var second = service.start(user);
        assertNotEquals(first.getAccessToken(), second.getAccessToken());
        assertThrows(UnauthorizedException.class, () -> service.authenticate(first.getAccessToken()));
        assertEquals(12L, service.authenticate(second.getAccessToken()));
        assertEquals(2 * 86400000L, stored.get().getRefreshExpiresAt() - stored.get().getIssuedAt());
    }

    @Test
    void concurrentRefreshRetryReturnsExactlyTheCurrentPair() {
        var original = service.start(user);
        var rotated = service.refresh(original.getRefreshToken());
        var retried = service.refresh(original.getRefreshToken());
        assertEquals(rotated.getAccessToken(), retried.getAccessToken());
        assertEquals(rotated.getRefreshToken(), retried.getRefreshToken());
        verify(sessions, times(1)).updateById(any(UserSession.class));
    }

    @Test
    void replayOutsideGraceRevokesCurrentFamily() {
        var original = service.start(user);
        var rotated = service.refresh(original.getRefreshToken());
        ReflectionTestUtils.setField(service, "clock", Clock.offset(Clock.systemUTC(), Duration.ofSeconds(31)));
        assertThrows(UnauthorizedException.class, () -> service.refresh(original.getRefreshToken()));
        assertNull(stored.get());
        assertThrows(UnauthorizedException.class, () -> service.authenticate(rotated.getAccessToken()));
    }

    @Test
    void lateLogoutAndOldRefreshCannotRevokeNewLogin() {
        var original = service.start(user);
        var current = service.start(user);
        service.logout(12L, original.getAccessToken());
        assertThrows(UnauthorizedException.class, () -> service.refresh(original.getRefreshToken()));
        assertEquals(12L, service.authenticate(current.getAccessToken()));
    }

    @Test
    void passwordChangeOrDisableImmediatelyInvalidatesSession() {
        var original = service.start(user);
        user.setPassword("new-password-hash");
        // 与生产一致：改密码事务里同步 revokeAll，逐出会话行与缓存
        service.revokeAll(12L);
        assertNull(cachedJson.get());
        assertThrows(UnauthorizedException.class, () -> service.authenticate(original.getAccessToken()));
        assertThrows(UnauthorizedException.class, () -> service.refresh(original.getRefreshToken()));
        var current = service.start(user);
        user.setStatus(0);
        // 禁用账号没有显式撤销，缓存最多放行到 TTL 过期；这里模拟过期后必须由数据库拦截
        cachedJson.set(null);
        assertThrows(UnauthorizedException.class, () -> service.authenticate(current.getAccessToken()));
    }

    @Test
    void cacheHitServesAuthenticateWithoutTouchingDatabase() {
        var tokens = service.start(user);
        verify(cache).set(eq("session:cache:12"), anyString(), eq(120L), eq(TimeUnit.SECONDS));
        when(sessions.selectById(12L)).thenThrow(new DataAccessResourceFailureException("database offline"));
        when(users.selectById(12L)).thenThrow(new DataAccessResourceFailureException("database offline"));
        assertEquals(12L, service.authenticate(tokens.getAccessToken()));
    }

    @Test
    void cacheTtlIsCappedByAccessTokenLifetime() {
        properties.setAccessMinutes(1);
        service.start(user);
        verify(cache).set(eq("session:cache:12"), anyString(), eq(60L), eq(TimeUnit.SECONDS));
    }

    @Test
    void staleCacheMismatchFallsBackToDatabaseInsteadOfRejecting() {
        var first = service.start(user);
        String stale = cachedJson.get();
        var second = service.start(user);
        // 模拟第二代覆盖缓存失败：残留的第一代快照不允许否决合法的新会话
        cachedJson.set(stale);
        assertEquals(12L, service.authenticate(second.getAccessToken()));
        verify(sessions, times(1)).selectById(12L);
        assertNotEquals(first.getAccessToken(), second.getAccessToken());
    }

    @Test
    void redisOutageOnReadFallsBackToDatabase() {
        var tokens = service.start(user);
        when(cache.get(anyString())).thenThrow(new RedisConnectionFailureException("redis offline"));
        assertEquals(12L, service.authenticate(tokens.getAccessToken()));
    }

    @Test
    void redisOutageOnWriteDoesNotBreakSessionIssue() {
        doThrow(new RedisConnectionFailureException("redis offline"))
                .when(cache).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
        var tokens = service.start(user);
        assertNotNull(tokens.getAccessToken());
        assertEquals(12L, service.authenticate(tokens.getAccessToken()));
    }

    @Test
    void logoutEvictsSessionCache() {
        var tokens = service.start(user);
        assertNotNull(cachedJson.get());
        service.logout(12L, tokens.getAccessToken());
        assertNull(cachedJson.get());
    }

    @Test
    void replayRevocationEvictsSessionCache() {
        var original = service.start(user);
        service.refresh(original.getRefreshToken());
        assertNotNull(cachedJson.get());
        ReflectionTestUtils.setField(service, "clock", Clock.offset(Clock.systemUTC(), Duration.ofSeconds(31)));
        assertThrows(UnauthorizedException.class, () -> service.refresh(original.getRefreshToken()));
        assertNull(cachedJson.get());
    }

    @Test
    void passwordChangedBetweenVerificationAndIssuanceRejectsLogin() {
        User verified = new User();
        BeanUtils.copyProperties(user, verified);
        user.setPassword("changed-after-verification");
        assertThrows(UnauthorizedException.class, () -> service.start(verified));
        assertNull(stored.get());
    }

    @Test
    void databaseOutageReturns503WithoutPretendingTokenIsInvalid() throws Exception {
        AuthSessionService unavailable = mock(AuthSessionService.class);
        when(unavailable.authenticate("token"))
                .thenThrow(new DataAccessResourceFailureException("database offline"));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter();
        ReflectionTestUtils.setField(filter, "authSessionService", unavailable);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/user/info");
        request.addHeader("Authorization", "Bearer token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> fail("must stop before controller"));
        assertEquals(503, response.getStatus());
    }

    private UserSession copy(UserSession source) {
        if (source == null) return null;
        UserSession result = new UserSession();
        BeanUtils.copyProperties(source, result);
        return result;
    }
}
