package com.example.firstspringboot.controller;

import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.dto.CreatorApplyDTO;
import com.example.firstspringboot.dto.CreatorReviewDTO;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.CreatorApplicationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({CreatorApplicationController.class, AdminCreatorController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, CreatorAuthorizationTest.CreatorProbe.class})
class CreatorAuthorizationTest {
    private static final long ACCOUNT_ID = 42L;
    private static final String TOKEN = "unchanged-token";
    private static final String APPLY = "/creator/apply";
    private static final String REVIEW = "/admin/creator/review";
    private static final String CREATOR_METHOD = "/authorization-test/creator";
    private static final String ADMIN_METHOD = "/authorization-test/admin";
    private static final String CREATOR_WORKSPACE = "/creator/workspace-probe";
    private static final String REVIEW_BODY = """
            {"applicationId":9,"status":"APPROVED"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthSessionService sessions;
    @MockitoBean
    private AccountRoleCache users;
    @MockitoBean
    private CreatorApplicationService applications;

    @Test
    void unauthenticatedApplicationGetsJsonForbidden() throws Exception {
        mvc.perform(post(APPLY).contentType(MediaType.APPLICATION_JSON).content("""
                        {"artistName":"Independent artist"}
                        """))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());

        verifyNoInteractions(sessions, users, applications);
    }

    @Test
    void unauthenticatedStatusAndReviewGetJsonForbidden() throws Exception {
        mvc.perform(get(APPLY + "/status"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());

        mvc.perform(post(REVIEW).contentType(MediaType.APPLICATION_JSON).content(REVIEW_BODY))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());

        verifyNoInteractions(sessions, users, applications);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "CREATOR"})
    void adminMethodAnnotationRejectsNonAdminWithJsonForbidden(UserRole role) throws Exception {
        authenticateAs(role);

        mvc.perform(withToken(get(ADMIN_METHOD)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void adminMethodAnnotationAllowsAdmin() throws Exception {
        authenticateAs(UserRole.ADMIN);

        mvc.perform(withToken(get(ADMIN_METHOD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(ACCOUNT_ID));
    }

    @Test
    void creatorExclusiveEndpointBlocksRegularUserAndAllowsCreatorAndAdmin() throws Exception {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);
        when(users.resolve(eq(ACCOUNT_ID), anyBoolean())).thenReturn(UserRole.USER, UserRole.CREATOR, UserRole.ADMIN);

        mvc.perform(withToken(get(CREATOR_WORKSPACE)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());

        for (int request = 0; request < 2; request++) {
            mvc.perform(withToken(get(CREATOR_WORKSPACE)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.success").value(true))
                    .andExpect(jsonPath("$.data").value(ACCOUNT_ID));
        }
    }

    @Test
    void regularUserCanSubmitAndQueryAnApplication() throws Exception {
        authenticateAs(UserRole.USER);

        mvc.perform(withToken(post(APPLY)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"artistName":"Independent artist","bio":"Bio","portfolioUrl":"https://example.com/portfolio"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        mvc.perform(withToken(get(APPLY + "/status")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(applications).apply(new CreatorApplyDTO("Independent artist", "Bio", "https://example.com/portfolio"));
        verify(applications).status();
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "CREATOR"})
    void nonAdminCannotReview(UserRole role) throws Exception {
        authenticateAs(role);

        mvc.perform(review())
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").isNotEmpty());

        verifyNoInteractions(applications);
    }

    @Test
    void adminCanReview() throws Exception {
        authenticateAs(UserRole.ADMIN);

        mvc.perform(review())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(applications).review(new CreatorReviewDTO(9L, CreatorApplicationStatus.APPROVED, null));
    }

    @Test
    void listApplicationsIsRestrictedToAdmin() throws Exception {
        mvc.perform(get("/admin/creator/applications"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        authenticateAs(UserRole.USER);
        mvc.perform(withToken(get("/admin/creator/applications")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        authenticateAs(UserRole.CREATOR);
        mvc.perform(withToken(get("/admin/creator/applications")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verifyNoInteractions(applications);

        authenticateAs(UserRole.ADMIN);
        when(applications.listApplications(CreatorApplicationStatus.PENDING, 1, 10))
                .thenReturn(new PageVO<>(1, 10, 0, java.util.List.of()));

        mvc.perform(withToken(get("/admin/creator/applications")
                        .param("status", "PENDING")
                        .param("page", "1")
                        .param("pageSize", "10")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.total").value(0));

        verify(applications).listApplications(CreatorApplicationStatus.PENDING, 1, 10);
    }

    @Test
    void blankArtistNameIsRejectedBeforeSubmitting() throws Exception {
        authenticateAs(UserRole.USER);

        mvc.perform(withToken(post(APPLY)).contentType(MediaType.APPLICATION_JSON).content("""
                        {"artistName":" "}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(applications);
    }

    @Test
    void creatorMethodHonorsCurrentDatabaseRoleWithTheSameToken() throws Exception {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);
        when(users.resolve(eq(ACCOUNT_ID), anyBoolean())).thenReturn(UserRole.USER, UserRole.CREATOR, UserRole.ADMIN, UserRole.USER);

        mvc.perform(withToken(get(CREATOR_METHOD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").isNotEmpty());
        for (int request = 0; request < 2; request++) {
            mvc.perform(withToken(get(CREATOR_METHOD)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").value(ACCOUNT_ID));
        }
        mvc.perform(withToken(get(CREATOR_METHOD)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void validTokenForMissingOrDisabledUserCannotAct() throws Exception {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);

        mvc.perform(review()).andExpect(status().isUnauthorized());

        verify(users).resolve(eq(ACCOUNT_ID), anyBoolean());
        verifyNoInteractions(applications);
    }

    private void authenticateAs(UserRole role) {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);
        when(users.resolve(eq(ACCOUNT_ID), anyBoolean())).thenReturn(role);
    }

    private MockHttpServletRequestBuilder review() {
        return withToken(post(REVIEW)).contentType(MediaType.APPLICATION_JSON).content(REVIEW_BODY);
    }

    private MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
    }

    @RestController
    static class CreatorProbe {
        @GetMapping(CREATOR_METHOD)
        @PreAuthorize("hasAnyRole('CREATOR', 'ADMIN')")
        public Result<Long> creatorMethod() {
            return Result.success(LoginUserContext.requireLoginId("请先登录"));
        }

        @GetMapping(ADMIN_METHOD)
        @PreAuthorize("hasRole('ADMIN')")
        public Result<Long> adminMethod() {
            return Result.success(LoginUserContext.requireLoginId("请先登录"));
        }

        @GetMapping(CREATOR_WORKSPACE)
        @PreAuthorize("hasAnyRole('CREATOR', 'ADMIN')")
        public Result<Long> creatorWorkspace() {
            return Result.success(LoginUserContext.requireLoginId("请先登录"));
        }
    }
}
