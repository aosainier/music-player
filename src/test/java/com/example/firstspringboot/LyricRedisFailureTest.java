package com.example.firstspringboot;

import com.example.firstspringboot.dto.AudioVersionDTO;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.firstspringboot.common.LyricConstants;
import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.service.impl.LyricCacheServiceImpl;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.service.LyricAudioService;
import com.example.firstspringboot.service.impl.LyricGenerationServiceImpl;
import com.example.firstspringboot.vo.LyricVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.Optional;
import com.example.firstspringboot.service.impl.LyricServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;

class LyricRedisFailureTest {

    private final LyricCacheServiceImpl cache = new LyricCacheServiceImpl();
    private final LyricServiceImpl service = new LyricServiceImpl();
    private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final SongLyricMapper mapper = mock(SongLyricMapper.class);
    private static final String CACHE_KEY = "lyric:published:v2:1:version";
    private static final String LRC = "[00:01.00]第一句\n[00:04.00]第二句";
    private final ObjectMapper json = new ObjectMapper();
    private final LyricAudioService audioService = mock(LyricAudioService.class);
    private final LyricGenerationServiceImpl generation = new LyricGenerationServiceImpl();
    private final SongLyricJobMapper jobMapper = mock(SongLyricJobMapper.class);

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(cache, "redisTemplate", redis);
        ReflectionTestUtils.setField(cache, "lyricProperties", new LyricProperties());
        ReflectionTestUtils.setField(service, "lyricCacheService", cache);
        ReflectionTestUtils.setField(service, "songLyricMapper", mapper);
        ReflectionTestUtils.setField(service, "lyricAudioService", audioService);
        ReflectionTestUtils.setField(service, "lyricGenerationService", generation);
        ReflectionTestUtils.setField(service, "objectMapper", json);
        ReflectionTestUtils.setField(generation, "songLyricJobMapper", jobMapper);
        ReflectionTestUtils.setField(generation, "songLyricMapper", mapper);
        ReflectionTestUtils.setField(generation, "lyricAudioService", audioService);
        ReflectionTestUtils.setField(generation, "lyricProperties", new LyricProperties());
        when(audioService.resolve(1L)).thenReturn(new AudioVersionDTO(Path.of("song.mp3"), "version"));
        ReflectionTestUtils.setField(service, "lyricProperties", new LyricProperties());
        when(redis.opsForValue()).thenReturn(values);
    }

    @Test
    void cacheHitReturnsContentAndOffsetWhenNoManualLyricExists() throws Exception {
        when(values.get(CACHE_KEY)).thenReturn(json.writeValueAsString(new LyricVO(1L, LRC, 1.5, "ready")));
        var result = service.getLyricBySongId(1L);
        assertEquals(LRC, result.getLrc());
        assertEquals(1.5, result.getLyricOffset());
        verify(mapper).selectById(1L);
        verifyNoInteractions(jobMapper);
    }

    @Test
    void outageFallsBackToPublishedSidecarResult() {
        when(audioService.readSidecarLrc(any())).thenReturn(Optional.of(LRC));
        when(values.get(CACHE_KEY)).thenThrow(new RedisConnectionFailureException("offline"));
        assertEquals(LRC, service.getLyricBySongId(1L).getLrc());
        assertEquals(LRC, service.getLyricBySongId(1L).getLrc());
        verify(values, times(1)).get(CACHE_KEY);
    }

    @Test
    void cacheWriteFailureDoesNotDiscardSidecarResult() {
        when(audioService.readSidecarLrc(any())).thenReturn(Optional.of(LRC));
        doThrow(new RedisConnectionFailureException("offline"))
                .when(values).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
        assertEquals(LRC, service.getLyricBySongId(1L).getLrc());
    }

    @Test
    void refreshSurvivesFailedInvalidation() {
        when(audioService.readSidecarLrc(any())).thenReturn(Optional.of(LRC));
        when(redis.delete(CACHE_KEY)).thenThrow(new RedisConnectionFailureException("offline"));
        assertEquals(LRC, service.refreshLyric(1L, false).getLrc());
    }

    @Test
    void currentManualVersionIgnoresOlderAudioVersionCache() {
        when(mapper.selectById(1L)).thenReturn(lyric(LRC));

        assertEquals(LRC, service.getLyricBySongId(1L).getLrc());
        verifyNoInteractions(values);
    }

    @Test
    void unverifiedDraftIsNotShownOrCached() {
        SongLyricJob job = new SongLyricJob();
        job.setStatus("review");
        job.setLrcContent(LRC);
        when(jobMapper.find(1L, "version")).thenReturn(job);
        LyricVO result = service.getLyricBySongId(1L);
        assertEquals("", result.getLrc());
        assertEquals("review", result.getStatus());
        verify(values, never()).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
        verify(jobMapper, never()).enqueue(1L, "version");
    }

    @Test
    void displaysSuppliedSidecarWithoutStartingRecognition() {
        var audio = new AudioVersionDTO(Path.of("song.mp3"), "version");
        when(audioService.readSidecarLrc(audio)).thenReturn(Optional.of(LRC));

        LyricVO result = service.getLyricBySongId(1L);
        assertEquals(LRC, result.getLrc());
        assertEquals("ready", result.getStatus());
        verifyNoInteractions(jobMapper);
    }

    @Test
    void manualLrcCannotValidateItselfWithoutIndependentReference() {
        SongLyric manual = lyric(LRC);
        manual.setRawContent(null);
        when(mapper.selectById(1L)).thenReturn(manual);

        assertEquals("", service.getLyricBySongId(1L).getLrc());
        verify(jobMapper).enqueue(1L, "version");
        verify(values, never()).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
    }

    @Test
    void manualLrcMissingPartOfReferenceIsNotPublished() {
        when(mapper.selectById(1L)).thenReturn(lyric("[00:01.00]第一句"));

        LyricVO result = service.getLyricBySongId(1L);
        assertEquals("", result.getLrc());
        assertEquals("review", result.getStatus());
        verifyNoInteractions(jobMapper);
        verify(values, never()).set(anyString(), anyString(), anyLong(), any(TimeUnit.class));
    }

    @Test
    void manualConflictStillAllowsValidatedSidecar() {
        var audio = new AudioVersionDTO(Path.of("song.mp3"), "version");
        when(mapper.selectById(1L)).thenReturn(lyric("[00:01.00]另一句"));
        when(audioService.readSidecarLrc(audio)).thenReturn(Optional.of(LRC));

        assertEquals(LRC, service.getLyricBySongId(1L).getLrc());
        verifyNoInteractions(jobMapper);
    }

    @Test
    void manualReferenceWithoutLrcStillEnqueues() {
        when(mapper.selectById(1L)).thenReturn(lyric(null));

        service.getLyricBySongId(1L);

        verify(jobMapper).enqueue(1L, "version");
    }

    @Test
    void alreadyQueuedTaskPausesForManualConflict() {
        SongLyricJob job = new SongLyricJob();
        job.setId(42L);
        job.setSongId(1L);
        job.setAudioVersion("version");
        job.setAttempts(0);
        when(jobMapper.next(anyLong())).thenReturn(job);
        when(jobMapper.claim(eq(42L), anyString(), anyLong(), anyLong(), eq(0), eq(2))).thenReturn(1);
        when(mapper.selectById(1L)).thenReturn(lyric("[00:01.00]另一句"));

        generation.processNext();

        verify(jobMapper).finish(eq(42L), anyString(), anyLong(), eq("review"), eq(0L),
                isNull(), eq(""), isNull());
    }

    @Test
    void onlyExplicitRetryRequeuesFailedJob() {
        SongLyricJob failed = new SongLyricJob();
        failed.setId(42L);
        failed.setStatus("failed");
        SongLyricJob pending = new SongLyricJob();
        pending.setStatus("pending");
        when(jobMapper.find(1L, "version")).thenReturn(failed, failed, failed, pending);

        assertEquals("failed", service.getLyricBySongId(1L).getStatus());
        assertEquals("failed", service.refreshLyric(1L, false).getStatus());
        verify(jobMapper, never()).requeueFailed(anyLong(), anyLong());
        assertEquals("pending", service.refreshLyric(1L, true).getStatus());
        verify(jobMapper).requeueFailed(eq(42L), anyLong());
    }

    @Test
    void onlyOneRecoveryProbeReachesRedis() throws Exception {
        AtomicLong deadline = (AtomicLong) ReflectionTestUtils.getField(cache, "retryAt");
        deadline.set(System.nanoTime() - TimeUnit.SECONDS.toNanos(1));
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(values.get("probe")).thenAnswer(invocation -> {
            entered.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            return "recovered";
        });
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try {
            var first = worker.submit(() -> cache.get("probe"));
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            assertNull(cache.get("probe"));
            verify(values, times(1)).get("probe");
            release.countDown();
            assertEquals("recovered", first.get(5, TimeUnit.SECONDS));
            assertEquals(0L, deadline.get());
        } finally {
            release.countDown();
            worker.shutdownNow();
        }
    }

    @Test
    void unexpectedRedisErrorsAlsoFallBackToSidecarAndAreLogged() {
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        Logger cacheLogger = (Logger) LoggerFactory.getLogger(LyricCacheServiceImpl.class);
        logs.start();
        cacheLogger.addAppender(logs);
        try {
            when(audioService.readSidecarLrc(any())).thenReturn(Optional.of(LRC));
            when(values.get(CACHE_KEY)).thenThrow(new RedisSystemException("WRONGTYPE operation not permitted", null));

            assertEquals(LRC, service.getLyricBySongId(1L).getLrc());
            assertEquals(LRC, service.getLyricBySongId(1L).getLrc());

            // 与连接故障同一降级策略：WRONGTYPE 等意外 Redis 错误不穿透接口；
            // 进入冷却后冷却期内不再访问 Redis。
            verify(values, times(1)).get(CACHE_KEY);
            // 失败不静默：首个故障必须留下带完整异常类型的 WARN 日志，供运维发现键类型冲突等配置缺陷。
            assertEquals(1, logs.list.size());
            assertTrue(logs.list.get(0).getFormattedMessage().contains("歌词缓存访问失败"));
            assertTrue(logs.list.get(0).getFormattedMessage().contains("RedisSystemException"));
        } finally {
            cacheLogger.detachAppender(logs);
        }
    }

    private SongLyric lyric(String text) {
        SongLyric result = new SongLyric();
        result.setSongId(1L);
        result.setLrcContent(text);
        result.setRawContent("第一句\r\n第二句");
        result.setSource(LyricConstants.MANUAL);
        result.setLyricOffset(1.5);
        return result;
    }
}
