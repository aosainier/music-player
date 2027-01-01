package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.enums.DailyRestoreResult;
import com.example.firstspringboot.event.SongPlayRecorded;

import com.example.firstspringboot.dto.RankPlayCountDTO;
import com.example.firstspringboot.mapper.SongPlayDailyStatsMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SongRankMaintenanceTest {
    private static final LocalDate TODAY = LocalDate.of(2021, 1, 1);
    private static final String TODAY_KEY = "rank:song:day:20210101";
    private static final String YESTERDAY_KEY = "rank:song:day:20201231";
    private static final String SURGE_KEY = "rank:song:surge:20210101";

    @Mock
    private SongPlayDailyStatsMapper stats;

    @Mock
    private RedisTemplate<String, String> redis;

    @Test
    void dailyJobResummarizesTwoCompletedShanghaiDays() throws NoSuchMethodException {
        service().summarizeDaily(TODAY);

        verify(stats).summarize(LocalDate.of(2020, 12, 30), TODAY);
        verifyNoInteractions(redis);
        Scheduled schedule = SongRankMaintenanceImpl.class.getMethod("summarizeDaily").getAnnotation(Scheduled.class);
        assertThat(schedule.zone()).isEqualTo("Asia/Shanghai");
        assertThat(schedule.cron()).endsWith(":0 10 0 * * *}");
    }

    @Test
    void surgeUsesPositiveDayDifferenceAndReplacesStaleMembersWithA48HourExpiry() throws NoSuchMethodException {
        service().calculateSurge(TODAY);

        ArgumentCaptor<RedisScript<Long>> script = ArgumentCaptor.captor();
        verify(redis).execute(script.capture(), eq(List.of(SURGE_KEY, TODAY_KEY, YESTERDAY_KEY)), eq("172800"));
        assertThat(script.getValue().getScriptAsString()).containsSubsequence(
                "redis.call('ZUNIONSTORE', KEYS[1], 2, KEYS[2], KEYS[3], 'WEIGHTS', 1, -1)",
                "redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', 0)",
                "redis.call('EXPIRE', KEYS[1], ARGV[1])");
        verifyNoInteractions(stats);
        Scheduled schedule = SongRankMaintenanceImpl.class.getMethod("refreshRanks").getAnnotation(Scheduled.class);
        assertThat(schedule.zone()).isEqualTo("Asia/Shanghai");
        assertThat(schedule.cron()).endsWith(":0 15 * * * *}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"2020-12-31", "20201231"})
    void rebuildReadsExactlyOneCompletedDayAndAtomicallyInstallsScoresWithExpiry(String date) {
        when(stats.sumPeriod(TODAY.minusDays(1), TODAY)).thenReturn(List.of(
                new RankPlayCountDTO(17L, 800L), new RankPlayCountDTO(22L, 3L)));
        when(redis.execute(any(), eq(List.of(YESTERDAY_KEY)), eq("1209600"), eq("800"), eq("17"), eq("3"), eq("22")))
                .thenReturn(1L);

        assertThat(service().rebuildRankFromDb(date)).isTrue();

        verify(stats).sumPeriod(TODAY.minusDays(1), TODAY);
        ArgumentCaptor<RedisScript<Long>> script = ArgumentCaptor.captor();
        verify(redis).execute(script.capture(), eq(List.of(YESTERDAY_KEY)),
                eq("1209600"), eq("800"), eq("17"), eq("3"), eq("22"));
        assertThat(script.getValue().getScriptAsString()).containsSubsequence(
                "redis.call('EXISTS', target)", "return 0", "redis.call('ZADD', target", "redis.call('EXPIRE', target");
    }

    @Test
    void rebuildPreservesAKeyThatAlreadyExists() {
        when(redis.hasKey(YESTERDAY_KEY)).thenReturn(true);

        assertThat(service().rebuildDaily(TODAY.minusDays(1))).isFalse();

        verify(redis).hasKey(YESTERDAY_KEY);
        verifyNoMoreInteractions(redis);
        verifyNoInteractions(stats);
    }

    @Test
    void rebuildReportsNoWriteWhenLivePlayCreatesTheKeyAfterTheExistenceCheck() {
        when(stats.sumPeriod(TODAY.minusDays(1), TODAY)).thenReturn(List.of(new RankPlayCountDTO(17L, 800L)));
        when(redis.execute(any(), eq(List.of(YESTERDAY_KEY)), eq("1209600"), eq("800"), eq("17"))).thenReturn(0L);

        assertThat(service().rebuildDaily(TODAY.minusDays(1))).isFalse();
    }

    @Test
    void rebuildDoesNotCreateAKeyWhenThereAreNoDailyStats() {
        when(stats.sumPeriod(TODAY.minusDays(1), TODAY)).thenReturn(List.of());

        assertThat(service().rebuildDaily(TODAY.minusDays(1))).isFalse();

        verify(redis).hasKey(YESTERDAY_KEY);
        verifyNoMoreInteractions(redis);
    }

    @Test
    void manualRestoreSummarizesClosedDayAndPreservesExistingDayRanking() {
        LocalDate day = TODAY.minusDays(1);
        when(redis.hasKey(YESTERDAY_KEY)).thenReturn(true);

        assertThat(service().restoreClosedDay(day)).isEqualTo(DailyRestoreResult.ALREADY_PRESENT);
        InOrder order = inOrder(stats, redis);
        order.verify(stats).summarize(day, TODAY);
        order.verify(redis).hasKey(YESTERDAY_KEY);
        verifyNoMoreInteractions(stats, redis);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service().restoreClosedDay(LocalDate.now(SongPlayRecorded.ZONE)));
    }

    @Test
    void recoveryRepairsARecreatedIsoWeekAndFillsMissingMonthWithClosedAndLiveCounts() {
        LocalDate recoveryDay = LocalDate.of(2021, 1, 3);
        String currentDay = "rank:song:day:20210103";
        String currentWeek = "rank:song:week:202053";
        String currentMonth = "rank:song:month:202101";
        String weekMarker = currentWeek + ":restored";
        String monthMarker = currentMonth + ":restored";
        LocalDate weekStart = LocalDate.of(2020, 12, 28);
        LocalDate monthStart = LocalDate.of(2021, 1, 1);
        String midnight = Long.toString(recoveryDay.plusDays(1).atStartOfDay(SongPlayRecorded.ZONE).toEpochSecond());
        when(redis.hasKey(anyString())).thenAnswer(invocation ->
                !List.of(currentMonth, weekMarker, monthMarker).contains(invocation.getArgument(0)));
        when(stats.sumPeriod(weekStart, recoveryDay)).thenReturn(List.of(new RankPlayCountDTO(17L, 50L)));
        when(stats.sumPeriod(monthStart, recoveryDay)).thenReturn(List.of(new RankPlayCountDTO(17L, 30L)));

        service().restoreRecentRanks(recoveryDay);

        verify(redis).hasKey("rank:song:day:20210102");
        verify(redis).hasKey("rank:song:day:20201220");
        verify(redis, never()).hasKey("rank:song:day:20201219");
        verify(redis).hasKey(weekMarker);
        verify(redis).hasKey(currentDay);
        InOrder database = inOrder(stats);
        database.verify(stats).summarize(weekStart, recoveryDay);
        database.verify(stats).sumPeriod(weekStart, recoveryDay);
        database.verify(stats).summarize(monthStart, recoveryDay);
        database.verify(stats).sumPeriod(monthStart, recoveryDay);
        ArgumentCaptor<RedisScript<Long>> script = ArgumentCaptor.captor();
        verify(redis).execute(script.capture(), eq(List.of(currentWeek, currentDay, weekMarker)),
                eq("5184000"), eq("50"), eq("17"), eq(midnight));
        verify(redis).execute(any(), eq(List.of(currentMonth, currentDay, monthMarker)),
                eq("15552000"), eq("30"), eq("17"), eq(midnight));
        assertThat(script.getValue().getScriptAsString()).containsSubsequence(
                "redis.call('TIME')", "redis.call('EXISTS', target)", "redis.call('EXISTS', marker)",
                "redis.call('EXISTS', today)", "redis.call('ZUNIONSTORE', target, 2, target, today)",
                "redis.call('SET', marker, '1', 'EX', ARGV[1])");
    }

    @Test
    void recoveryPreservesMarkedPeriodsAndExistingPeriodsThatLackTodaysRank() {
        LocalDate recoveryDay = LocalDate.of(2021, 1, 3);
        String currentDay = "rank:song:day:20210103";
        String monthMarker = "rank:song:month:202101:restored";
        when(redis.hasKey(anyString())).thenAnswer(invocation ->
                !List.of(currentDay, monthMarker).contains(invocation.getArgument(0)));

        service().restoreRecentRanks(recoveryDay);

        verify(redis).hasKey("rank:song:week:202053:restored");
        verify(redis).hasKey(monthMarker);
        verify(redis).hasKey(currentDay);
        verifyNoInteractions(stats);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "2020-02-30", "20210230", "2020/12/31"})
    void rebuildRejectsMalformedDates(String date) {
        assertThatIllegalArgumentException().isThrownBy(() -> service().rebuildRankFromDb(date));

        verifyNoInteractions(stats, redis);
    }

    private SongRankMaintenanceImpl service() {
        return new SongRankMaintenanceImpl(stats, redis);
    }
}
