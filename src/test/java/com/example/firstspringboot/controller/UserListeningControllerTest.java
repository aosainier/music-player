package com.example.firstspringboot.controller;

import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.filter.JwtAuthenticationFilter;
import com.example.firstspringboot.mapper.SongPlayEventMapper;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.UserListeningService;
import com.example.firstspringboot.vo.ListeningReportVO;
import com.example.firstspringboot.vo.PlayHistoryItemVO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserListeningController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, UserListeningService.class})
class UserListeningControllerTest {
    private static final String HISTORY_PATH = "/user/play-history";
    private static final String REPORT_PATH = "/user/listening-report";
    private static final long USER_ID = 42L;
    private static final String TOKEN = "listening-token";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SongPlayEventMapper events;

    @MockitoBean
    private AuthSessionService authSessionService;
    @MockitoBean
    private UserMapper users;

    @ParameterizedTest
    @ValueSource(strings = {HISTORY_PATH, REPORT_PATH})
    void guestsCannotReadPersonalListeningData(String path) throws Exception {
        mvc.perform(get(path).param("userId", "42"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(events, authSessionService);
    }

    @Test
    void expiredTokenCannotReadListeningData() throws Exception {
        when(authSessionService.authenticate(TOKEN)).thenThrow(new UnauthorizedException("登录已过期"));

        mvc.perform(get(REPORT_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(events);
    }

    @Test
    void historyUsesDefaultPageAndReturnsSongMetadataAndPlayTime() throws Exception {
        var playedAt = LocalDateTime.of(2026, 12, 18, 9, 12, 3);
        when(events.countHistory(USER_ID, false)).thenReturn(1L);
        when(events.selectHistory(USER_ID, 0L, 20, false)).thenReturn(List.of(
                new PlayHistoryItemVO(21L, 5L, "Example song", "Example artist", "/cover.jpg", playedAt, 35)));

        mvc.perform(authenticatedGet(HISTORY_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.pageSize").value(20))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(21))
                .andExpect(jsonPath("$.data.items[0].songId").value(5))
                .andExpect(jsonPath("$.data.items[0].name").value("Example song"))
                .andExpect(jsonPath("$.data.items[0].artist").value("Example artist"))
                .andExpect(jsonPath("$.data.items[0].cover").value("/cover.jpg"))
                .andExpect(jsonPath("$.data.items[0].playedAt").value("2026-12-18T09:12:03"))
                .andExpect(jsonPath("$.data.items[0].playDurationSeconds").value(35));

        verify(events).countHistory(USER_ID, false);
        verify(events).selectHistory(USER_ID, 0L, 20, false);
        verifyNoMoreInteractions(events);
    }

    @Test
    void deduplicatedHistoryUsesTheTokenIdentityAndOffsetsTheRequestedPage() throws Exception {
        when(events.countHistory(USER_ID, true)).thenReturn(21L);
        when(events.selectHistory(USER_ID, 20L, 10, true)).thenReturn(List.of(
                new PlayHistoryItemVO(8L, 3L, null, null, null, LocalDateTime.of(2026, 12, 15, 8, 0), 30)));

        mvc.perform(authenticatedGet(HISTORY_PATH).param("userId", "999")
                        .param("page", "3").param("pageSize", "10").param("deduplicate", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(3))
                .andExpect(jsonPath("$.data.pageSize").value(10))
                .andExpect(jsonPath("$.data.total").value(21))
                .andExpect(jsonPath("$.data.items[0].songId").value(3));

        verify(events).countHistory(USER_ID, true);
        verify(events).selectHistory(USER_ID, 20L, 10, true);
        verifyNoMoreInteractions(events);
    }

    @Test
    void outOfRangeHistoryPageReturnsEmptyItemsWithoutFetchingRecords() throws Exception {
        when(events.countHistory(USER_ID, false)).thenReturn(1L);

        mvc.perform(authenticatedGet(HISTORY_PATH).param("page", Integer.toString(Integer.MAX_VALUE))
                        .param("pageSize", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items").isEmpty());

        verify(events).countHistory(USER_ID, false);
        verifyNoMoreInteractions(events);
    }

    @ParameterizedTest
    @CsvSource({"page, 0", "pageSize, 0", "pageSize, 101", "page, not-a-number", "deduplicate, maybe"})
    void invalidHistoryParametersAreRejectedBeforeAnyQuery(String name, String value) throws Exception {
        mvc.perform(authenticatedGet(HISTORY_PATH).param(name, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        verifyNoInteractions(events);
    }

    @Test
    void reportUsesTheTokenIdentityAndReturnsRoundedMinutesAndRankings() throws Exception {
        when(events.selectListeningTotals(USER_ID)).thenReturn(new ListeningReportVO.Totals(2L, 61L));
        when(events.selectTopArtists(USER_ID)).thenReturn(List.of(new ListeningReportVO.Artist("Artist", 2L)));
        when(events.selectTopSongs(USER_ID)).thenReturn(List.of(
                new ListeningReportVO.Song(5L, "Song", "Artist", "/cover.jpg", 2L)));

        mvc.perform(authenticatedGet(REPORT_PATH).param("userId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalPlayCount").value(2))
                .andExpect(jsonPath("$.data.totalDurationSeconds").value(61))
                .andExpect(jsonPath("$.data.totalDurationMinutes").value(1.02))
                .andExpect(jsonPath("$.data.topArtists[0].artist").value("Artist"))
                .andExpect(jsonPath("$.data.topArtists[0].playCount").value(2))
                .andExpect(jsonPath("$.data.topSongs[0].songId").value(5))
                .andExpect(jsonPath("$.data.topSongs[0].name").value("Song"))
                .andExpect(jsonPath("$.data.topSongs[0].artist").value("Artist"))
                .andExpect(jsonPath("$.data.topSongs[0].cover").value("/cover.jpg"))
                .andExpect(jsonPath("$.data.topSongs[0].playCount").value(2));

        verify(events).selectListeningTotals(USER_ID);
        verify(events).selectTopArtists(USER_ID);
        verify(events).selectTopSongs(USER_ID);
        verifyNoMoreInteractions(events);
    }

    @Test
    void reportWithoutPlaysReturnsZeroTotalsAndEmptyRankings() throws Exception {
        when(events.selectListeningTotals(USER_ID)).thenReturn(new ListeningReportVO.Totals(0L, 0L));
        when(events.selectTopArtists(USER_ID)).thenReturn(List.of());
        when(events.selectTopSongs(USER_ID)).thenReturn(List.of());

        mvc.perform(authenticatedGet(REPORT_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalPlayCount").value(0))
                .andExpect(jsonPath("$.data.totalDurationSeconds").value(0))
                .andExpect(jsonPath("$.data.totalDurationMinutes").value(0.0))
                .andExpect(jsonPath("$.data.topArtists").isEmpty())
                .andExpect(jsonPath("$.data.topSongs").isEmpty());
    }

    private MockHttpServletRequestBuilder authenticatedGet(String path) {
        when(authSessionService.authenticate(TOKEN)).thenReturn(USER_ID);
        when(users.selectActiveRole(USER_ID)).thenReturn(UserRole.USER);
        return get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
    }
}
