package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.mapper.AnnualListeningMapper;
import com.example.firstspringboot.mapper.AnnualReportMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.firstspringboot.dto.AnnualListeningRowDTO;
import com.example.firstspringboot.vo.AnnualListeningStatsVO.Totals;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AnnualListeningServiceTest {
    private static final LocalDate LEAP = LocalDate.of(2024, 2, 29);

    @Test
    void emptyTotalsAreIndependentAcrossMonthsAndReports() {
        var first = UserListeningServiceImpl.aggregate(2025, List.of());
        first.getMonthly().get(1).setSeconds(7);

        assertThat(first.getMonthly().get(2).getSeconds()).isZero();
        var second = UserListeningServiceImpl.aggregate(2025, List.of());
        assertThat(second.getMonthly().get(1).getSeconds()).isZero();
    }

    @Test
    void readsOnlyTheLoggedInUsersCalendarYearAndFillsEmptyBuckets() {
        AnnualListeningMapper mapper = mock(AnnualListeningMapper.class);
        var service = new UserListeningServiceImpl(null, mapper, mock(AnnualReportMapper.class), new ObjectMapper(), null);
        try {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(42L, null, List.of()));
            assertThatThrownBy(() -> service.statistics(9999)).isInstanceOf(IllegalArgumentException.class);
            verifyNoInteractions(mapper);
            var result = service.statistics(2024);
            verify(mapper).selectDaily(42L, LocalDate.of(2024, 1, 1).atStartOfDay(),
                    LocalDate.of(2025, 1, 1).atStartOfDay());
            assertThat(result.getMonthly()).hasSize(12);
            assertThat(result.getSeasonal()).hasSize(4);
            assertThat(result.getTimePeriods()).hasSize(5);
            assertThat(result.getTopSongs()).isEmpty();
            assertThat(result.getRepeatPlayCount()).isZero();
            assertThat(result.getFavoriteArtist()).isNull();
            assertThat(result.getLatestNightPlay()).isNull();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void accountsForOldDataAndUsesOnlyActualSamplesForNightRecords() {
        var report = UserListeningServiceImpl.aggregate(2024, List.of(
                new AnnualListeningRowDTO(LEAP, 4, 1L, "A", " X ", "摇滚", 40L, 1L, 40L, 0L, LEAP.atTime(4, 6)),
                new AnnualListeningRowDTO(LEAP, 4, 2L, "B", "X", "流行", 50L, 1L, 0L, 30L, null),
                new AnnualListeningRowDTO(LEAP.plusDays(1), 2, 1L, "A", "X", "摇滚", 20L, 1L, 20L, 0L,
                        LEAP.plusDays(1).atTime(2, 59)),
                new AnnualListeningRowDTO(LEAP.plusDays(1), 5, 3L, null, null, " ", 7L, 0L, 7L, 0L,
                        LEAP.plusDays(1).atTime(5, 1)),
                new AnnualListeningRowDTO(LEAP.plusDays(2), 10, 3L, null, null, null, 0L, 1L, 0L, 0L, null)));
        assertThat(report.getListeningDays()).isEqualTo(2);
        assertThat(report.getSongCount()).isEqualTo(3);
        assertThat(report.getTotalPlayCount()).isEqualTo(4);
        assertThat(report.getRepeatPlayCount()).isEqualTo(1);
        assertThat(report.getTotalDurationSeconds()).isEqualTo(117);
        assertThat(report.getFavoriteArtist().getPlayCount()).isEqualTo(3);
        assertThat(report.getTopSongs().get(0).getSongId()).isEqualTo(1L);
        assertThat(report.getMonthly().get(2)).isEqualTo(new Totals(90, 2));
        assertThat(report.getSeasonal().get("冬")).isEqualTo(new Totals(90, 2));
        assertThat(report.getSeasonal().get("春")).isEqualTo(new Totals(27, 2));
        assertThat(report.getTimePeriods().get("深夜")).isEqualTo(new Totals(110, 3));
        assertThat(report.getGenres().get("摇滚")).isEqualTo(new Totals(60, 2));
        assertThat(report.getCoverage().getMissingGenreSeconds()).isEqualTo(7);
        assertThat(report.getCoverage().getTrackedSeconds()).isEqualTo(67);
        assertThat(report.getCoverage().getUnsplitSessionSeconds()).isEqualTo(20);
        assertThat(report.getCoverage().getLegacySeconds()).isEqualTo(30);
        assertThat(report.getLatestNightPlay().getLastPlayedAt()).isEqualTo(LEAP.atTime(4, 6));
    }

    @Test
    void countsRepeatsOutsideTheTopTenWithoutSubtractingShortListens() {
        var rows = LongStream.rangeClosed(1, 13).mapToObj(id ->
                new AnnualListeningRowDTO(LEAP, 10, id, "test", "artist", null,
                        id == 1 ? 5L : 90L, id == 1 ? 0L : 3L, 0L, 0L, null)).toList();
        var report = UserListeningServiceImpl.aggregate(2024, rows);
        assertThat(report.getTopSongs()).hasSize(10);
        assertThat(report.getSongCount()).isEqualTo(13);
        assertThat(report.getTotalPlayCount()).isEqualTo(36);
        assertThat(report.getRepeatPlayCount()).isEqualTo(24);
    }

    @Test
    void ranksOnlyEffectivePlaysAndBreaksTiesConsistently() {
        var rows = LongStream.rangeClosed(1, 13).mapToObj(id ->
                new AnnualListeningRowDTO(LEAP, 2, id, "test", "未知歌手", null,
                        30L, id == 1 ? 0L : 1L, 0L, 0L, null)).toList();
        var report = UserListeningServiceImpl.aggregate(2024, rows);
        assertThat(report.getTopSongs()).hasSize(10);
        assertThat(report.getTopSongs().get(0).getSongId()).isEqualTo(2L);
        assertThat(report.getFavoriteArtist()).isNull();
        assertThat(report.getLatestNightPlay()).isNull();
    }
}
