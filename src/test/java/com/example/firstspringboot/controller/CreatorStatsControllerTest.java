package com.example.firstspringboot.controller;

import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.filter.JwtAuthenticationFilter;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.CreatorSongService;
import com.example.firstspringboot.vo.CreatorStatsOverviewVO;
import com.example.firstspringboot.vo.SongDailyTrendPointVO;
import com.example.firstspringboot.vo.SongPlayTrendVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CreatorSongController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class CreatorStatsControllerTest {

    private static final long ACCOUNT_ID = 42L;
    private static final String TOKEN = "creator-stats-token";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthSessionService sessions;
    @MockitoBean
    private AccountRoleCache users;
    @MockitoBean
    private CreatorSongService creatorSongService;
    @Test
    void unauthenticatedRequestsGetJsonForbidden() throws Exception {
        mvc.perform(get("/creator/stats/overview"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        mvc.perform(get("/creator/stats/song/7/trend"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(sessions, users, creatorSongService);
    }

    @Test
    void regularUserIsBlockedFromAllCreatorStatsEndpoints() throws Exception {
        authenticateAs(UserRole.USER);

        mvc.perform(get("/creator/stats/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        mvc.perform(get("/creator/stats/song/7/trend")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(creatorSongService);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CREATOR", "ADMIN"})
    void creatorAndAdminCanQueryOverviewAndTrends(UserRole role) throws Exception {
        authenticateAs(role);
        when(creatorSongService.overview())
                .thenReturn(new CreatorStatsOverviewVO(3L, 1280L, 64L, 95L));
        when(creatorSongService.songTrend(7L, 7))
                .thenReturn(new SongPlayTrendVO(7L, "夜航船", 7, 18L, List.of(
                        new SongDailyTrendPointVO(LocalDate.of(2026, 12, 13), 0L),
                        new SongDailyTrendPointVO(LocalDate.of(2026, 12, 14), 12L)
                )));
        when(creatorSongService.songTrend(7L, 30))
                .thenReturn(new SongPlayTrendVO(7L, "夜航船", 30, 18L, List.of(
                        new SongDailyTrendPointVO(LocalDate.of(2026, 11, 20), 4L)
                )));

        mvc.perform(get("/creator/stats/overview")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.songCount").value(3))
                .andExpect(jsonPath("$.data.totalPlayCount").value(1280))
                .andExpect(jsonPath("$.data.totalLikeCount").value(64))
                .andExpect(jsonPath("$.data.yesterdayPlayCount").value(95));

        mvc.perform(get("/creator/stats/song/7/trend")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.songId").value(7))
                .andExpect(jsonPath("$.data.songName").value("夜航船"))
                .andExpect(jsonPath("$.data.days").value(7))
                .andExpect(jsonPath("$.data.likeCount").value(18))
                .andExpect(jsonPath("$.data.trend[0].date").value("2026-12-13"))
                .andExpect(jsonPath("$.data.trend[0].playCount").value(0))
                .andExpect(jsonPath("$.data.trend[1].date").value("2026-12-14"))
                .andExpect(jsonPath("$.data.trend[1].playCount").value(12));

        mvc.perform(get("/creator/stats/song/7/trend?days=30")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.days").value(30))
                .andExpect(jsonPath("$.data.trend[0].date").value("2026-11-20"))
                .andExpect(jsonPath("$.data.trend[0].playCount").value(4));

        verify(creatorSongService).overview();
        verify(creatorSongService).songTrend(7L, 7);
        verify(creatorSongService).songTrend(7L, 30);
    }

    @Test
    void nonOwnerTrendRequestReturnsJsonForbidden() throws Exception {
        authenticateAs(UserRole.CREATOR);
        when(creatorSongService.songTrend(9L, 7))
                .thenThrow(new AccessDeniedException("无权查看他人的作品数据"));

        mvc.perform(get("/creator/stats/song/9/trend")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void invalidDaysReturnsBadRequest() throws Exception {
        authenticateAs(UserRole.CREATOR);
        when(creatorSongService.songTrend(7L, 15))
                .thenThrow(new IllegalArgumentException("统计天数仅支持 7 或 30"));

        mvc.perform(get("/creator/stats/song/7/trend?days=15")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.success").value(false));

        mvc.perform(get("/creator/stats/song/7/trend?days=abc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.success").value(false));
    }

    private void authenticateAs(UserRole role) {
        when(sessions.authenticate(TOKEN)).thenReturn(ACCOUNT_ID);
        when(users.resolve(eq(ACCOUNT_ID), anyBoolean())).thenReturn(role);
    }
}
