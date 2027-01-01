package com.example.firstspringboot.security;

import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JwtRoleLookupTest {

    private static final long USER_ID = 42L;
    private static final String TOKEN = "same-access-token";
    private final AuthSessionService sessions = mock(AuthSessionService.class);
    private final AccountRoleCache cache = mock(AccountRoleCache.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter();

    JwtRoleLookupTest() {
        ReflectionTestUtils.setField(filter, "authSessionService", sessions);
        ReflectionTestUtils.setField(filter, "accountRoleCache", cache);
        when(sessions.authenticate(TOKEN)).thenReturn(USER_ID);
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/password-reset/send-code", "/password-reset/verify", "/password-reset/confirm",
            "/user/login", "/user/register", "/user/phone-login", "/user/send-code",
            "/captcha", "/auth/refresh"
    })
    void sessionEntryPointsIgnoreOldAccessToken(String path) throws Exception {
        var request = new MockHttpServletRequest();
        request.setServletPath(path);
        request.addHeader("Authorization", "Bearer expired");
        var chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isSameAs(request);
        verifyNoInteractions(sessions, cache);
    }

    @ParameterizedTest
    @CsvSource({
        "GET,/songs/1,false",
        "GET,/user/login/history,false",
        "GET,/report/mine,false",
        "HEAD,/report/mine,false",
        "GET,/admin/songs/1/moderation,true",
        "GET,/creator/songs,true",
        "GET,/file/private,true",
        "POST,/report,true"
    })
    void privilegedRoutesAndMutationsRequireAnAuthoritativeLookup(String method, String path,
                                                                  boolean forceFresh) throws Exception {
        when(cache.resolve(USER_ID, forceFresh)).thenReturn(UserRole.CREATOR);
        assertThat(authenticate(method, path).role()).isEqualTo("ROLE_CREATOR");
        verify(cache).resolve(USER_ID, forceFresh);
    }

    @Test
    void sameTokenGetsFreshRoleAtEachProtectedEntryAndDisabledAccountIsRejected() throws Exception {
        when(cache.resolve(USER_ID, true)).thenReturn(UserRole.USER, UserRole.CREATOR, UserRole.USER, null);
        assertThat(authenticate("GET", "/creator/songs").role()).isEqualTo("ROLE_USER");
        assertThat(authenticate("GET", "/creator/songs").role()).isEqualTo("ROLE_CREATOR");
        assertThat(authenticate("GET", "/creator/songs").role()).isEqualTo("ROLE_USER");

        Lookup disabled = authenticate("GET", "/creator/songs");
        assertThat(disabled.role()).isNull();
        assertThat(disabled.status()).isEqualTo(401);
        verify(sessions, times(4)).authenticate(TOKEN);
    }

    private Lookup authenticate(String method, String path) throws Exception {
        var request = new MockHttpServletRequest(method, "/api" + path);
        request.setContextPath("/api");
        request.setServletPath(path);
        request.addHeader("Authorization", "Bearer " + TOKEN);
        var response = new MockHttpServletResponse();
        var role = new AtomicReference<String>();
        SecurityContextHolder.clearContext();
        filter.doFilter(request, response, (req, res) -> {
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            assertThat(authentication.getName()).isEqualTo(Long.toString(USER_ID));
            assertThat(authentication.getAuthorities()).singleElement()
                    .satisfies(authority -> role.set(authority.getAuthority()));
        });
        return new Lookup(role.get(), response.getStatus());
    }

    private record Lookup(String role, int status) {
    }
}
