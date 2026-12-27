package com.example.firstspringboot.controller;

import com.example.firstspringboot.config.SecurityConfig;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.filter.JwtAuthenticationFilter;
import com.example.firstspringboot.mapper.AnnualListeningMapper;
import com.example.firstspringboot.mapper.AnnualReportMapper;
import com.example.firstspringboot.mapper.SongPlayEventMapper;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.service.AnnualListeningService;
import com.example.firstspringboot.service.AnnualMessageClient;
import com.example.firstspringboot.service.AnnualPortraitService;
import com.example.firstspringboot.service.AnnualReportService;
import com.example.firstspringboot.service.AuthSessionService;
import com.example.firstspringboot.service.UserListeningService;
import com.example.firstspringboot.vo.AnnualListeningRow;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({UserListeningController.class, AnnualListeningController.class})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, UserListeningService.class,
        AnnualListeningService.class, AnnualReportService.class, AnnualPortraitService.class})
class UserListeningControllerTest {
    private static final String HISTORY_PATH = "/user/play-history";
    private static final String REPORT_PATH = "/user/listening-report";
    private static final String ANNUAL_PATH = "/user/annual-report";
    private static final String REBUILD_PATH = ANNUAL_PATH + "/rebuild";
    private static final long USER_ID = 42L;
    private static final String TOKEN = "listening-token";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SongPlayEventMapper events;

    @MockitoBean
    private AnnualListeningMapper annual;

    @MockitoBean
    private AnnualReportMapper snapshots;

    @MockitoBean
    private AnnualMessageClient messages;

    @Test
    void reportCombinesBackendNumbersWithPolishedGreetingForTheLoggedInUser() throws Exception {
        var start = LocalDate.of(2024, 1, 1);
        var rows = IntStream.range(0, 3).mapToObj(i -> new AnnualListeningRow(start.plusDays(i), 2,
                7L, "歌曲", "歌手", "民谣", 120L, 4L, 120L, 0L, null)).toList();
        when(annual.selectDaily(USER_ID, start.atStartOfDay(), start.plusYears(1).atStartOfDay()))
                .thenReturn(rows);
        when(messages.polish(anyString())).thenReturn(Optional.of("愿音乐陪你度过静谧的夜晚。"));
        mvc.perform(authenticatedGet(ANNUAL_PATH).param("year", "2024"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stats.repeatPlayCount").value(11))
                .andExpect(jsonPath("$.data.portrait.tags[1].numerator").value(11))
                .andExpect(jsonPath("$.data.portrait.tags[1].denominator").value(12))
                .andExpect(jsonPath("$.data.portrait.tags[2].label").value("偏爱民谣"))
                .andExpect(jsonPath("$.data.portrait.source").value("AI"))
                .andExpect(jsonPath("$.data.portrait.message")
                        .value("2024 年，你有 3 天在听歌，有效播放 12 次。愿音乐陪你度过静谧的夜晚。"));
    }

    @Test
    void currentYearPreviewsOnlyTheSignedInUsersDataWithoutSavingASnapshot() throws Exception {
        int year = Year.now(ZoneId.of("Asia/Shanghai")).getValue();
        mvc.perform(authenticatedGet(ANNUAL_PATH).param("year", Integer.toString(year)).param("userId", "99"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.year").value(year))
                .andExpect(jsonPath("$.data.mode").value("PREVIEW"))
                .andExpect(jsonPath("$.data.portrait.source").value("TEMPLATE"))
                .andExpect(jsonPath("$.data.portrait.tags").isEmpty())
                .andExpect(jsonPath("$.data.generatedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.empty").value(true))
                .andExpect(jsonPath("$.data.stats.totalDurationSeconds").value(0))
                .andExpect(jsonPath("$.data.stats.topSongs").isEmpty());

        verify(annual).selectDaily(USER_ID, LocalDateTime.of(year, 1, 1, 0, 0),
                LocalDateTime.of(year + 1, 1, 1, 0, 0));
        verifyNoInteractions(snapshots);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void historicalReportAndRebuildUseOnlyTheSignedInUserAndServerVersion(boolean rebuild) throws Exception {
        when(snapshots.save(eq(USER_ID), eq(2024), eq(2), anyString())).thenReturn(1);
        mvc.perform(authenticated(rebuild ? post(REBUILD_PATH) : get(ANNUAL_PATH))
                        .param("year", "2024").param("userId", "99").param("version", "88"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.year").value(2024))
                .andExpect(jsonPath("$.data.version").value(2))
                .andExpect(jsonPath("$.data.mode").value("SNAPSHOT"))
                .andExpect(jsonPath("$.data.portrait.sufficientData").value(false))
                .andExpect(jsonPath("$.data.portrait.message").isNotEmpty())
                .andExpect(jsonPath("$.data.generatedAt").isNotEmpty())
                .andExpect(jsonPath("$.data.empty").value(true))
                .andExpect(jsonPath("$.data.stats.totalPlayCount").value(0))
                .andExpect(jsonPath("$.data.stats.monthly['2'].seconds").value(0))
                .andExpect(jsonPath("$.data.stats.topSongs").isEmpty());

        verify(annual).selectDaily(USER_ID, LocalDateTime.of(2024, 1, 1, 0, 0),
                LocalDateTime.of(2025, 1, 1, 0, 0));
        if (!rebuild) verify(snapshots).find(USER_ID, 2024, 2);
        verify(snapshots).ensureRow(USER_ID, 2024, 2);
        verify(snapshots).lock(USER_ID, 2024, 2);
        verify(snapshots).save(eq(USER_ID), eq(2024), eq(2), anyString());
        verifyNoMoreInteractions(snapshots, annual);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1969", "9999", "invalid"})
    void invalidYearsAreRejectedBeforeReadingOrUpdatingAnySnapshot(String year) throws Exception {
        mvc.perform(authenticatedGet(ANNUAL_PATH).param("year", year))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        mvc.perform(authenticated(post(REBUILD_PATH)).param("year", year))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
        verifyNoInteractions(snapshots, annual);
    }

    @Test
    void annualStatsIgnoreForgedUserAndUseExclusiveYearEnd() throws Exception {
        mvc.perform(authenticatedGet("/user/listening-stats").param("year", "2024").param("userId", "99"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.year").value(2024))
                .andExpect(jsonPath("$.data.monthly['2'].seconds").value(0))
                .andExpect(jsonPath("$.data.topSongs").isEmpty());
        verify(annual).selectDaily(USER_ID, LocalDateTime.of(2024, 1, 1, 0, 0),
                LocalDateTime.of(2025, 1, 1, 0, 0));
    }

    @MockitoBean
    private AuthSessionService authSessionService;
    @MockitoBean
    private UserMapper users;

    @ParameterizedTest
    @ValueSource(strings = {HISTORY_PATH, REPORT_PATH, "/user/listening-stats", ANNUAL_PATH})
    void guestsCannotReadPersonalListeningData(String path) throws Exception {
        mvc.perform(get(path).param("userId", "42").param("year", "2024"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(events, authSessionService, annual, snapshots);
    }

    @Test
    void guestsCannotRebuildPersonalListeningData() throws Exception {
        mvc.perform(post(REBUILD_PATH).param("userId", "42").param("year", "2024"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(events, authSessionService, annual, snapshots);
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
        return authenticated(get(path));
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
        when(authSessionService.authenticate(TOKEN)).thenReturn(USER_ID);
        when(users.selectActiveRole(USER_ID)).thenReturn(UserRole.USER);
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + TOKEN);
    }
}
