package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.LyricConstants;
import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.dto.AdminLyricApproveDTO;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.security.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AdminLyricReviewService;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.vo.AdminLyricReviewVO;
import com.example.firstspringboot.vo.LyricVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminLyricController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class AdminLyricControllerTest {

    private static final long ACCOUNT_ID = 1L;
    private static final String TOKEN = "admin-lyric-token";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthSessionService sessions;
    @MockitoBean
    private AccountRoleCache users;
    @MockitoBean
    private AdminLyricReviewService adminLyricReviewService;

    @Test
    void unauthenticatedRequestsGetJsonForbidden() throws Exception {
        mvc.perform(get("/admin/lyrics/review-queue"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mvc.perform(post("/admin/lyrics/10/approve"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verifyNoInteractions(sessions, users, adminLyricReviewService);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"USER", "CREATOR"})
    void nonAdminRolesAreForbidden(UserRole role) throws Exception {
        authenticateAs(role);

        mvc.perform(get("/admin/lyrics/review-queue")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mvc.perform(post("/admin/lyrics/10/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verifyNoInteractions(adminLyricReviewService);
    }

    @Test
    void adminCanListReviewQueueAndApproveWithOrWithoutBody() throws Exception {
        authenticateAs(UserRole.ADMIN);

        AdminLyricReviewVO item = new AdminLyricReviewVO(
                101L, 10L, "晴天", "歌手", "https://cdn/cover.jpg",
                "https://cdn/preview.mp3", "ver1", "review", 2,
                "参考词", "[00:01.00]草稿歌词", 0.0, null);
        when(adminLyricReviewService.listReviewQueue(1, 20))
                .thenReturn(new PageVO<>(1, 20, 1, List.of(item)));
        when(adminLyricReviewService.approve(10L, null))
                .thenReturn(new LyricVO(10L, "[00:01.00]草稿歌词", 0.0, LyricConstants.READY));
        when(adminLyricReviewService.approve(10L, new AdminLyricApproveDTO("[00:01.00]修正歌词", 0.5, null, null)))
                .thenReturn(new LyricVO(10L, "[00:01.00]修正歌词", 0.5, LyricConstants.READY));

        mvc.perform(get("/admin/lyrics/review-queue")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].songName").value("晴天"))
                .andExpect(jsonPath("$.data.items[0].previewUrl").value("https://cdn/preview.mp3"));

        mvc.perform(post("/admin/lyrics/10/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ready"));

        mvc.perform(post("/admin/lyrics/10/approve")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lrcContent\":\"[00:01.00]修正歌词\",\"lyricOffset\":0.5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ready"))
                .andExpect(jsonPath("$.data.lrc").value("[00:01.00]修正歌词"));

        verify(adminLyricReviewService).listReviewQueue(1, 20);
        verify(adminLyricReviewService).approve(10L, null);
        verify(adminLyricReviewService).approve(10L, new AdminLyricApproveDTO("[00:01.00]修正歌词", 0.5, null, null));
    }

    private void authenticateAs(UserRole role) {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);
        when(users.resolve(eq(ACCOUNT_ID), anyBoolean())).thenReturn(role);
    }
}
