package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.common.SongPlayRecorded;
import com.example.firstspringboot.enums.SongRankType;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.vo.SongRankVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SongRankServiceTest {
    private static final LocalDate DAY = LocalDate.of(2021, 1, 1);
    private static final LocalDateTime NOW = DAY.atTime(12, 0);
    private static final String DAY_KEY = "rank:song:day:20210101";
    private static final String WEEK_KEY = "rank:song:week:202053";
    private static final String MONTH_KEY = "rank:song:month:202101";
    private static final String SURGE_KEY = "rank:song:surge:20210101";

    @Mock
    private RedisTemplate<String, String> redis;
    @Mock
    private SongMapper songs;
    @Mock
    private ZSetOperations<String, String> zsets;

    @BeforeAll
    static void initMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "song-rank-test"), Song.class);
    }

    @ParameterizedTest
    @CsvSource({"2021-01-01, 20210101, 202053, 202101", "2018-12-31, 20181231, 201901, 201812"})
    void writesAllPeriodsWithIsoWeekYearAndExpectedTtls(LocalDate day, String daySuffix,
                                                        String weekSuffix, String monthSuffix) {
        service().recordPlay(new SongPlayRecorded(17L, day));

        ArgumentCaptor<RedisScript<Long>> script = ArgumentCaptor.captor();
        verify(redis).execute(script.capture(), eq(List.of("rank:song:day:" + daySuffix,
                "rank:song:week:" + weekSuffix, "rank:song:month:" + monthSuffix)), eq("17"));
        assertThat(script.getValue().getScriptAsString())
                .contains("ZINCRBY", "EXPIRE", "1209600", "5184000", "15552000")
                .contains("index > 1 and redis.call('EXISTS', key) == 0", "redis.call('DEL', key .. ':restored')");
    }

    @ParameterizedTest
    @CsvSource({"DAY, rank:song:day:20210101", "WEEK, rank:song:week:202053", "MONTH, rank:song:month:202101"})
    void readsTopRangeAndKeepsRedisOrderRegardlessOfDatabaseOrder(SongRankType type, String key) {
        when(redis.opsForZSet()).thenReturn(zsets);
        when(zsets.reverseRangeWithScores(key, 0, 2)).thenReturn(orderedTuples(
                TypedTuple.of("7", 23d), TypedTuple.of("99", 10d), TypedTuple.of("4", 3d)));
        when(songs.selectByIds(Set.of(7L, 99L, 4L))).thenReturn(List.of(song(4), song(7)));

        List<SongRankVO> rank = service().list(type, 3, NOW);

        assertThat(rank).extracting(row -> row.getSong().getId()).containsExactly(7L, 4L);
        assertThat(rank).extracting(SongRankVO::getHeat).containsExactly(23d, 3d);
        verify(songs).selectByIds(Set.of(7L, 99L, 4L));
    }

    @Test
    void missingDayRankReturnsEmptyWithoutQueryingSongs() {
        when(redis.opsForZSet()).thenReturn(zsets);
        when(zsets.reverseRangeWithScores(DAY_KEY, 0, 19)).thenReturn(null);

        assertThat(service().list(SongRankType.DAY, 20, NOW)).isEmpty();
        verifyNoInteractions(songs);
    }

    @Test
    void emptySurgeRankFallsBackToTodayWithRequestedLimit() {
        when(redis.opsForZSet()).thenReturn(zsets);
        when(zsets.reverseRangeWithScores(SURGE_KEY, 0, 0)).thenReturn(Set.of());
        when(zsets.reverseRangeWithScores(DAY_KEY, 0, 0)).thenReturn(Set.of(TypedTuple.of("8", 19d)));
        when(songs.selectByIds(Set.of(8L))).thenReturn(List.of(song(8)));

        List<SongRankVO> rank = service().list(SongRankType.SURGE, 1, NOW);

        assertThat(rank).singleElement().satisfies(row -> {
            assertThat(row.getSong().getId()).isEqualTo(8L);
            assertThat(row.getHeat()).isEqualTo(19d);
        });
        verify(zsets).reverseRangeWithScores(SURGE_KEY, 0, 0);
        verify(zsets).reverseRangeWithScores(DAY_KEY, 0, 0);
    }

    @Test
    void newSongsAreFilteredInSqlAndRankedByTodaysHeatThenRecency() {
        Song cold = song(1, NOW.minusDays(5));
        Song olderHot = song(2, NOW.minusDays(15));
        Song newerHot = song(3, NOW.minusDays(1));
        when(songs.selectList(any())).thenReturn(List.of(cold, olderHot, newerHot));
        when(redis.opsForZSet()).thenReturn(zsets);
        when(zsets.score(DAY_KEY, "1", "2", "3")).thenReturn(Arrays.asList(null, 6d, 6d));

        List<SongRankVO> rank = service().list(SongRankType.NEW, 3, NOW);

        assertThat(rank).extracting(row -> row.getSong().getId()).containsExactly(3L, 2L, 1L);
        assertThat(rank).extracting(SongRankVO::getHeat).containsExactly(6d, 6d, 0d);
        ArgumentCaptor<LambdaQueryWrapper<Song>> query = ArgumentCaptor.captor();
        verify(songs).selectList(query.capture());
        assertThat(query.getValue().getSqlSegment())
                .contains("audit_status")
                .contains("publish_status")
                .contains("moderation_status")
                .contains("create_time BETWEEN DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 30 DAY) AND CURRENT_TIMESTAMP");
        assertThat(query.getValue().getParamNameValuePairs().values())
                .containsExactlyInAnyOrder(SongAuditStatus.APPROVED, SongPublishStatus.ONLINE, SongModerationStatus.NORMAL);
    }

    @Test
    void cachedRankEntriesHideOfflineBannedAndPendingSongs() {
        Song visible = song(1, NOW);
        Song offline = song(2, NOW);
        offline.setPublishStatus(SongPublishStatus.OFFLINE);
        Song banned = song(3, NOW);
        banned.setModerationStatus(SongModerationStatus.BANNED);
        Song pending = song(4, NOW);
        pending.setAuditStatus(SongAuditStatus.PENDING);

        when(redis.opsForZSet()).thenReturn(zsets);
        when(zsets.reverseRangeWithScores(DAY_KEY, 0, 9)).thenReturn(orderedTuples(
                TypedTuple.of("3", 100d), TypedTuple.of("2", 90d), TypedTuple.of("4", 80d), TypedTuple.of("1", 50d)));
        when(songs.selectByIds(Set.of(3L, 2L, 4L, 1L))).thenReturn(List.of(visible, offline, banned, pending));

        List<SongRankVO> rank = service().list(SongRankType.DAY, 10, NOW);

        assertThat(rank).extracting(row -> row.getSong().getId()).containsExactly(1L);
    }

    @Test
    void publishedRankEventIsHandledAfterCommitAndIgnoredAfterRollback() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(AsyncTestConfig.class);
            context.getBeanFactory().registerSingleton("redisTemplate", redis);
            context.registerBean(SongMapper.class, () -> songs);
            context.registerBean(SongRankServiceImpl.class);
            context.refresh();
            TransactionTemplate transaction = new TransactionTemplate(new SynchronizingTestTransactionManager());
            SongPlayRecorded event = new SongPlayRecorded(17L, DAY);

            transaction.executeWithoutResult(status -> {
                context.publishEvent(event);
                verifyNoInteractions(redis);
            });
            verify(redis).execute(ArgumentMatchers.<RedisScript<Long>>any(),
                    eq(List.of(DAY_KEY, WEEK_KEY, MONTH_KEY)), eq("17"));
            clearInvocations(redis);

            transaction.executeWithoutResult(status -> {
                context.publishEvent(event);
                status.setRollbackOnly();
            });
            verifyNoInteractions(redis);
        }
    }

    private SongRankServiceImpl service() {
        return new SongRankServiceImpl(redis, songs);
    }

    @SafeVarargs
    private static Set<TypedTuple<String>> orderedTuples(TypedTuple<String>... tuples) {
        return new LinkedHashSet<>(Arrays.asList(tuples));
    }

    private static Song song(long id) {
        return song(id, NOW);
    }

    private static Song song(long id, LocalDateTime createTime) {
        Song song = new Song();
        song.setId(id);
        song.setCreateTime(createTime);
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.ONLINE);
        song.setModerationStatus(SongModerationStatus.NORMAL);
        return song;
    }

    @EnableAsync
    @EnableTransactionManagement
    @TestConfiguration(proxyBeanMethods = false)
    static class AsyncTestConfig {
        @Bean
        SyncTaskExecutor taskExecutor() {
            return new SyncTaskExecutor();
        }
    }

    private static final class SynchronizingTestTransactionManager extends AbstractPlatformTransactionManager {
        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    }
}
