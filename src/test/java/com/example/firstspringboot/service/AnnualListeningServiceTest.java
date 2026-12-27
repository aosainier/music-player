package com.example.firstspringboot.service;

import com.example.firstspringboot.mapper.AnnualListeningMapper;
import com.example.firstspringboot.vo.AnnualListeningRow;
import com.example.firstspringboot.vo.AnnualListeningStats.Totals;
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
    void readsOnlyTheLoggedInUsersCalendarYearAndFillsEmptyBuckets() {
        AnnualListeningMapper mapper = mock(AnnualListeningMapper.class);
        var service = new AnnualListeningService(mapper);
        try {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(42L, null, List.of()));
            assertThatThrownBy(() -> service.statistics(9999)).isInstanceOf(IllegalArgumentException.class);
            verifyNoInteractions(mapper);
            var result = service.statistics(2024);
            verify(mapper).selectDaily(42L, LocalDate.of(2024, 1, 1).atStartOfDay(),
                    LocalDate.of(2025, 1, 1).atStartOfDay());
            assertThat(result.monthly()).hasSize(12);
            assertThat(result.seasonal()).hasSize(4);
            assertThat(result.timePeriods()).hasSize(5);
            assertThat(result.topSongs()).isEmpty();
            assertThat(result.repeatPlayCount()).isZero();
            assertThat(result.favoriteArtist()).isNull();
            assertThat(result.latestNightPlay()).isNull();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void accountsForOldDataAndUsesOnlyActualSamplesForNightRecords() {
        var report = AnnualListeningService.aggregate(2024, List.of(
                new AnnualListeningRow(LEAP, 4, 1L, "A", " X ", "摇滚", 40L, 1L, 40L, 0L, LEAP.atTime(4, 6)),
                new AnnualListeningRow(LEAP, 4, 2L, "B", "X", "流行", 50L, 1L, 0L, 30L, null),
                new AnnualListeningRow(LEAP.plusDays(1), 2, 1L, "A", "X", "摇滚", 20L, 1L, 20L, 0L,
                        LEAP.plusDays(1).atTime(2, 59)),
                new AnnualListeningRow(LEAP.plusDays(1), 5, 3L, null, null, " ", 7L, 0L, 7L, 0L,
                        LEAP.plusDays(1).atTime(5, 1)),
                new AnnualListeningRow(LEAP.plusDays(2), 10, 3L, null, null, null, 0L, 1L, 0L, 0L, null)));
        assertThat(report.listeningDays()).isEqualTo(2);
        assertThat(report.songCount()).isEqualTo(3);
        assertThat(report.totalPlayCount()).isEqualTo(4);
        assertThat(report.repeatPlayCount()).isEqualTo(1);
        assertThat(report.totalDurationSeconds()).isEqualTo(117);
        assertThat(report.favoriteArtist().playCount()).isEqualTo(3);
        assertThat(report.topSongs().get(0).songId()).isEqualTo(1L);
        assertThat(report.monthly().get(2)).isEqualTo(new Totals(90, 2));
        assertThat(report.seasonal().get("冬")).isEqualTo(new Totals(90, 2));
        assertThat(report.seasonal().get("春")).isEqualTo(new Totals(27, 2));
        assertThat(report.timePeriods().get("深夜")).isEqualTo(new Totals(110, 3));
        assertThat(report.genres().get("摇滚")).isEqualTo(new Totals(60, 2));
        assertThat(report.coverage().missingGenreSeconds()).isEqualTo(7);
        assertThat(report.coverage().trackedSeconds()).isEqualTo(67);
        assertThat(report.coverage().unsplitSessionSeconds()).isEqualTo(20);
        assertThat(report.coverage().legacySeconds()).isEqualTo(30);
        assertThat(report.latestNightPlay().lastPlayedAt()).isEqualTo(LEAP.atTime(4, 6));
    }

    @Test
    void countsRepeatsOutsideTheTopTenWithoutSubtractingShortListens() {
        var rows = LongStream.rangeClosed(1, 13).mapToObj(id ->
                new AnnualListeningRow(LEAP, 10, id, "test", "artist", null,
                        id == 1 ? 5L : 90L, id == 1 ? 0L : 3L, 0L, 0L, null)).toList();
        var report = AnnualListeningService.aggregate(2024, rows);
        assertThat(report.topSongs()).hasSize(10);
        assertThat(report.songCount()).isEqualTo(13);
        assertThat(report.totalPlayCount()).isEqualTo(36);
        assertThat(report.repeatPlayCount()).isEqualTo(24);
    }

    @Test
    void ranksOnlyEffectivePlaysAndBreaksTiesConsistently() {
        var rows = LongStream.rangeClosed(1, 13).mapToObj(id ->
                new AnnualListeningRow(LEAP, 2, id, "test", "未知歌手", null,
                        30L, id == 1 ? 0L : 1L, 0L, 0L, null)).toList();
        var report = AnnualListeningService.aggregate(2024, rows);
        assertThat(report.topSongs()).hasSize(10);
        assertThat(report.topSongs().get(0).songId()).isEqualTo(2L);
        assertThat(report.favoriteArtist()).isNull();
        assertThat(report.latestNightPlay()).isNull();
    }
}
