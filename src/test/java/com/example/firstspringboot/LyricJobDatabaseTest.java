package com.example.firstspringboot;

import com.example.firstspringboot.dto.LyricJobDispatchDTO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.firstspringboot.common.LyricConstants;
import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.controller.LyricController;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.mapper.LyricJobOutboxMapper;
import com.example.firstspringboot.mapper.LyricJobStageMapper;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.LyricAudioService;
import com.example.firstspringboot.dto.AudioVersionDTO;
import com.example.firstspringboot.service.LyricCacheService;
import com.example.firstspringboot.service.LyricGenerationService;
import com.example.firstspringboot.task.LyricRabbitScheduler;
import com.example.firstspringboot.service.LyricService;
import com.example.firstspringboot.service.impl.LyricAudioServiceImpl;
import com.example.firstspringboot.service.impl.LyricGenerationServiceImpl;
import com.example.firstspringboot.service.impl.LyricGenerationServiceImpl.LyricWorker;
import com.example.firstspringboot.dto.LyricWorkerResultDTO;
import com.example.firstspringboot.service.impl.LyricServiceImpl;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.amqp.core.MessageListener;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.SimpleMessageListenerContainer;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import javax.sql.DataSource;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * M02a 真实隔离 MySQL + 可控 Worker 状态机测试。
 * 显式启用 RUN_MYSQL_LYRIC_TEST=true 后，仅允许连接本机指定端口的 music 库，
 * 每次测试创建临时歌曲与临时音频并在结束后完整清理。
 */
@SpringJUnitConfig(classes = LyricJobDatabaseTest.TestConfig.class,
        initializers = ConfigDataApplicationContextInitializer.class)
@EnabledIfEnvironmentVariable(named = "RUN_MYSQL_LYRIC_TEST", matches = "true")
class LyricJobDatabaseTest {

    private static final long BASE_TIME_MS = 1_700_000_000_000L;
    private static final long TIMEOUT_SECONDS = 60L;
    private static final long LEASE_MARGIN_SECONDS = 60L;
    private static final long LEASE_MS = TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS + LEASE_MARGIN_SECONDS);
    private static final long RETRY_DELAY_SECONDS = 15L;
    private static final long RETRY_DELAY_MS = TimeUnit.SECONDS.toMillis(RETRY_DELAY_SECONDS);
    private static final long FAILED_COOLDOWN_SECONDS = 300L;
    private static final long FAILED_COOLDOWN_MS = TimeUnit.SECONDS.toMillis(FAILED_COOLDOWN_SECONDS);
    private static final int MAX_ATTEMPTS = 2;
    private static final int WAIT_SECONDS = 10;

    private static final String REFERENCE_TEXT = "清晨的光落在窗台\n微风翻动旧书页";
    private static final String CONTENT_A = "[00:01.00]清晨的光落在窗台（旧A）\n[00:05.00]微风翻动旧书页（旧A）";
    private static final String CONTENT_B = "[00:01.00]清晨的光落在窗台\n[00:05.00]微风翻动旧书页";
    private static final String DRAFT_UNVERIFIED_1 = "[00:01.00]未通过校验草稿第一轮\n[00:05.00]未通过校验草稿第二句";
    private static final String DRAFT_UNVERIFIED_2 = "[00:01.00]未通过校验草稿第二轮\n[00:05.00]仅应停留在待复核";
    private static final String DRAFT_MISSING_TIMINGS = "[00:01.00]只有第一行带时间\n第二行缺少时间轴";

    @TempDir
    Path tempMusicDir;

    @Resource
    private SongMapper songMapper;
    @Resource
    private SongLyricMapper songLyricMapper;
    @Resource
    private SongLyricJobMapper realJobMapper;
    @Resource
    private LyricJobOutboxMapper outboxMapper;
    @Resource
    private LyricJobStageMapper stageMapper;
    @Resource
    private LyricAudioService lyricAudioService;
    @Resource
    private LyricGenerationServiceImpl generationService;
    @Resource
    private LyricService lyricService;
    @Resource
    private LyricController lyricController;
    @Resource
    private LyricProperties props;
    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private RedisTemplate<String, String> redisTemplate;
    @Resource
    private RecordingCacheService cacheService;
    @Resource
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;
    private MutableClock clock;
    private final List<Long> createdSongIds = new ArrayList<>();

    @BeforeEach
    void setup() {
        Integer activeJobs = jdbc.queryForObject(
                "SELECT COUNT(*) FROM song_lyric_job WHERE status IN ('pending', 'running')", Integer.class);
        assertEquals(0, activeJobs,
                "测试库中存在未清理的 pending/running 任务，请使用干净的隔离 MySQL 实例运行 M02a 测试");

        clock = new MutableClock(BASE_TIME_MS);
        props.setMusicDir(tempMusicDir.toAbsolutePath().toString());
        props.getGeneration().setEnabled(true);
        props.getGeneration().getRabbit().setEnabled(false);
        props.getGeneration().setMaxAttempts(MAX_ATTEMPTS);
        props.getGeneration().setTimeoutSeconds(TIMEOUT_SECONDS);
        props.getGeneration().setRetryDelaySeconds(RETRY_DELAY_SECONDS);
        props.getGeneration().setFailedRetryCooldownSeconds(FAILED_COOLDOWN_SECONDS);
        props.getGeneration().setCacheSeconds(60);

        cacheService.clear();
        ReflectionTestUtils.setField(generationService, "clock", clock);
        mockMvc = MockMvcBuilders.standaloneSetup(lyricController).build();
    }

    @AfterEach
    void cleanup() {
        for (Long songId : createdSongIds) {
            jdbc.update("DELETE FROM song_lyric_job WHERE song_id = ?", songId);
            jdbc.update("DELETE FROM song_lyric WHERE song_id = ?", songId);
            jdbc.update("DELETE FROM song WHERE id = ?", songId);
        }
        createdSongIds.clear();
        cacheService.clear();
        ReflectionTestUtils.setField(generationService, "clock", Clock.systemUTC());
    }

    /**
     * 验收条件 1：A、B 同时竞争同一歌曲和音频版本。
     * 当前租约内只有一个成功，另一个不会启动同一轮处理。
     */
    @Test
    void concurrentWorkersCompeteWithinLeaseOnlyOneClaimsAndProcesses() throws Exception {
        SongFixture fixture = createSongWithReference(REFERENCE_TEXT);
        LyricHttpResponse enqueued = getLyricHttp(fixture.songId());
        assertEquals("pending", enqueued.status());
        assertEquals("", enqueued.lrc());

        JobRow initial = loadJobRow(fixture.songId(), fixture.audio().getVersion());
        assertEquals("pending", initial.status());
        assertEquals(0, initial.attempts());

        CountDownLatch winnerEntered = new CountDownLatch(1);
        CountDownLatch releaseWinner = new CountDownLatch(1);
        AtomicInteger aRuns = new AtomicInteger();
        AtomicInteger bRuns = new AtomicInteger();

        RecordingJobMapper mapperA = new RecordingJobMapper(realJobMapper);
        RecordingJobMapper mapperB = new RecordingJobMapper(realJobMapper);

        LyricGenerationServiceImpl workerA = createWorkerInstance(clock, mapperA.proxy(), (audio, ref, emb, attempt) -> {
            aRuns.incrementAndGet();
            winnerEntered.countDown();
            assertTrue(releaseWinner.await(WAIT_SECONDS, TimeUnit.SECONDS));
            return new LyricWorkerResultDTO(true, CONTENT_B);
        });
        LyricGenerationServiceImpl workerB = createWorkerInstance(clock, mapperB.proxy(), (audio, ref, emb, attempt) -> {
            bRuns.incrementAndGet();
            winnerEntered.countDown();
            assertTrue(releaseWinner.await(WAIT_SECONDS, TimeUnit.SECONDS));
            return new LyricWorkerResultDTO(true, CONTENT_B);
        });

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> futureA = pool.submit(() -> {
                barrier.await(WAIT_SECONDS, TimeUnit.SECONDS);
                workerA.processNext();
                return null;
            });
            Future<?> futureB = pool.submit(() -> {
                barrier.await(WAIT_SECONDS, TimeUnit.SECONDS);
                workerB.processNext();
                return null;
            });

            assertTrue(winnerEntered.await(WAIT_SECONDS, TimeUnit.SECONDS), "必须有且仅有一个 worker 进入执行");

            // 等待落选线程退出 processNext，确保竞争已结束
            Future<?> loserFuture = aRuns.get() == 1 ? futureB : futureA;
            loserFuture.get(WAIT_SECONDS, TimeUnit.SECONDS);

            assertEquals(1, aRuns.get() + bRuns.get(), "同一轮只能有一个 worker 启动处理");
            int totalClaimed = mapperA.sumClaimRows() + mapperB.sumClaimRows();
            assertEquals(1, totalClaimed, "数据库 claim 影响行数合计必须为 1");

            JobRow running = loadJobRow(fixture.songId(), fixture.audio().getVersion());
            assertEquals("running", running.status());
            assertEquals(1, running.attempts());
            assertNotNull(running.executionToken());
            assertEquals(BASE_TIME_MS + LEASE_MS, running.leaseUntil());

            // 在当前租约内（甚至推进到租约前 1ms），落选方再次轮询也不会启动处理
            clock.setMillis(running.leaseUntil() - 1);
            LyricGenerationServiceImpl loser = aRuns.get() == 1 ? workerB : workerA;
            RecordingJobMapper loserMapper = aRuns.get() == 1 ? mapperB : mapperA;
            loser.processNext();
            assertEquals(0, loserMapper.sumClaimRows(), "租约有效期内落选方不应领取成功");
            assertEquals(1, aRuns.get() + bRuns.get(), "租约有效期内落选方不应启动处理");

            // 运行中读取接口不返回草稿
            LyricHttpResponse whileRunning = getLyricHttp(fixture.songId());
            assertEquals("running", whileRunning.status());
            assertEquals("", whileRunning.lrc());
            assertEquals(0, cacheService.putCount());

            // 放行胜出者完成提交
            releaseWinner.countDown();
            Future<?> winnerFuture = aRuns.get() == 1 ? futureA : futureB;
            winnerFuture.get(WAIT_SECONDS, TimeUnit.SECONDS);

            RecordingJobMapper winnerMapper = aRuns.get() == 1 ? mapperA : mapperB;
            assertEquals(1, winnerMapper.sumFinishRows());
            JobRow ready = loadJobRow(fixture.songId(), fixture.audio().getVersion());
            assertEquals("ready", ready.status());
            assertEquals(1, ready.attempts());
            assertNull(ready.executionToken());
            assertEquals(CONTENT_B, ready.lrcContent());

            LyricHttpResponse published = getLyricHttp(fixture.songId());
            assertEquals("ready", published.status());
            assertEquals(CONTENT_B, published.lrc());
            assertEquals(1, cacheService.putCount());

            System.out.printf("[M02a-1] songId=%d state=pending->running(attempts=1)->ready(attempts=1) " +
                            "claimRows(A=%d,B=%d) runs(A=%d,B=%d) finishRows(winner=%d) http=%s%n",
                    fixture.songId(), mapperA.sumClaimRows(), mapperB.sumClaimRows(),
                    aRuns.get(), bRuns.get(), winnerMapper.sumFinishRows(), published.status());
        } finally {
            releaseWinner.countDown();
            pool.shutdownNow();
        }
    }

    /**
     * 验收条件 2（边界）：单独覆盖租约刚到期的精确边界。
     * - now == lease_until - 1：竞争者 next/claim 均拒绝（0 行），原持有者 finish 成功（1 行）。
     * - now == lease_until：原持有者 finish 被拒绝（0 行，lease_until > now 为假），
     *   同时竞争者 next/claim 可立即接管（1 行，lease_until <= now 为真）并提交内容 B。
     */
    @Test
    void exactLeaseBoundaryRejectsBeforeExpiryAndAllowsTakeoverAtExactExpiry() throws Exception {
        // 边界子场景 A：now == lease_until - 1
        SongFixture songBeforeExpiry = createSongWithReference(REFERENCE_TEXT);
        getLyricHttp(songBeforeExpiry.songId());

        CountDownLatch a1Entered = new CountDownLatch(1);
        CountDownLatch a1Release = new CountDownLatch(1);
        RecordingJobMapper mapperA1 = new RecordingJobMapper(realJobMapper);
        RecordingJobMapper mapperB1 = new RecordingJobMapper(realJobMapper);
        AtomicInteger b1Runs = new AtomicInteger();

        LyricGenerationServiceImpl workerA1 = createWorkerInstance(clock, mapperA1.proxy(), (audio, ref, emb, attempt) -> {
            a1Entered.countDown();
            assertTrue(a1Release.await(WAIT_SECONDS, TimeUnit.SECONDS));
            return new LyricWorkerResultDTO(true, CONTENT_B);
        });
        LyricGenerationServiceImpl workerB1 = createWorkerInstance(clock, mapperB1.proxy(), (audio, ref, emb, attempt) -> {
            b1Runs.incrementAndGet();
            return new LyricWorkerResultDTO(true, CONTENT_B);
        });

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<?> a1Future = pool.submit(workerA1::processNext);
            assertTrue(a1Entered.await(WAIT_SECONDS, TimeUnit.SECONDS));

            JobRow running1 = loadJobRow(songBeforeExpiry.songId(), songBeforeExpiry.audio().getVersion());
            long lease1 = running1.leaseUntil();
            assertEquals(BASE_TIME_MS + LEASE_MS, lease1);

            // 推进到 lease_until - 1
            clock.setMillis(lease1 - 1);
            assertNull(realJobMapper.next(lease1 - 1), "now == lease_until - 1 时 next 必须返回 null");
            assertEquals(0, realJobMapper.claim(running1.id(), UUID.randomUUID().toString(),
                    lease1 - 1, lease1 + LEASE_MS, 1, MAX_ATTEMPTS),
                    "now == lease_until - 1 时直接 claim 必须影响 0 行");
            workerB1.processNext();
            assertEquals(0, b1Runs.get(), "now == lease_until - 1 时竞争者不应启动");

            // 原持有者在 lease_until - 1 提交应成功（1 行）
            a1Release.countDown();
            a1Future.get(WAIT_SECONDS, TimeUnit.SECONDS);
            assertEquals(1, mapperA1.lastFinishRows(), "now == lease_until - 1 时原持有者 finish 应影响 1 行");
            JobRow ready1 = loadJobRow(songBeforeExpiry.songId(), songBeforeExpiry.audio().getVersion());
            assertEquals("ready", ready1.status());
            assertEquals(CONTENT_B, ready1.lrcContent());

            // 边界子场景 B：now == lease_until（精确到期瞬间）
            clock.setMillis(BASE_TIME_MS + 10_000L);
            SongFixture songAtExpiry = createSongWithReference(REFERENCE_TEXT);
            getLyricHttp(songAtExpiry.songId());

            CountDownLatch a2Entered = new CountDownLatch(1);
            CountDownLatch a2Release = new CountDownLatch(1);
            RecordingJobMapper mapperA2 = new RecordingJobMapper(realJobMapper);
            RecordingJobMapper mapperB2 = new RecordingJobMapper(realJobMapper);

            LyricGenerationServiceImpl workerA2 = createWorkerInstance(clock, mapperA2.proxy(), (audio, ref, emb, attempt) -> {
                a2Entered.countDown();
                assertTrue(a2Release.await(WAIT_SECONDS, TimeUnit.SECONDS));
                return new LyricWorkerResultDTO(true, CONTENT_A);
            });
            LyricGenerationServiceImpl workerB2 = createWorkerInstance(clock, mapperB2.proxy(), (audio, ref, emb, attempt) ->
                    new LyricWorkerResultDTO(true, CONTENT_B));

            Future<?> a2Future = pool.submit(workerA2::processNext);
            assertTrue(a2Entered.await(WAIT_SECONDS, TimeUnit.SECONDS));

            JobRow running2 = loadJobRow(songAtExpiry.songId(), songAtExpiry.audio().getVersion());
            long lease2 = running2.leaseUntil();
            String tokenA2 = running2.executionToken();

            // 精确推进到 now == lease_until：即使 B 尚未接管，A 在到期瞬间写回也必须影响 0 行
            clock.setMillis(lease2);
            a2Release.countDown();
            a2Future.get(WAIT_SECONDS, TimeUnit.SECONDS);
            assertEquals(0, mapperA2.lastFinishRows(),
                    "now == lease_until 时原持有者 finish 必须被 lease_until > now 拒绝（影响 0 行）");

            JobRow stillExpiredRunning = loadJobRow(songAtExpiry.songId(), songAtExpiry.audio().getVersion());
            assertEquals("running", stillExpiredRunning.status());
            assertEquals(1, stillExpiredRunning.attempts());
            assertEquals(tokenA2, stillExpiredRunning.executionToken());
            assertNull(stillExpiredRunning.lrcContent());

            // 同一时刻 now == lease_until，B 立刻可接管（影响 1 行）并提交内容 B
            SongLyricJob candidate = realJobMapper.next(lease2);
            assertNotNull(candidate, "now == lease_until 时 next 必须返回到期任务");
            assertEquals(running2.id(), candidate.getId());

            workerB2.processNext();
            assertEquals(1, mapperB2.lastClaimRows(), "now == lease_until 时 B 接管 claim 应影响 1 行");
            assertEquals(1, mapperB2.lastFinishRows(), "B 在新租约内 finish 应影响 1 行");

            JobRow ready2 = loadJobRow(songAtExpiry.songId(), songAtExpiry.audio().getVersion());
            assertEquals("ready", ready2.status());
            assertEquals(2, ready2.attempts());
            assertNull(ready2.executionToken());
            assertEquals(CONTENT_B, ready2.lrcContent());

            LyricHttpResponse http2 = getLyricHttp(songAtExpiry.songId());
            assertEquals("ready", http2.status());
            assertEquals(CONTENT_B, http2.lrc());

            System.out.printf("[M02a-2-boundary] beforeExpiry(now=L-1): claimProbe=0, A.finish=1; " +
                            "atExpiry(now=L): A.finish=0, B.claim=1, B.finish=1, httpStatus=%s%n",
                    http2.status());
        } finally {
            a1Release.countDown();
            pool.shutdownNow();
        }
    }

    /**
     * 验收条件 2（主场景）：控制 A 超时，B 接管并提交内容 B，随后 A 才返回内容 A。
     * 同时覆盖两个竞态时点：
     * 1) B 已提交内容 B 后，迟到的 A 返回内容 A：A 写回影响 0 行、DB 保留 B、GET /songs/{id}/lyric 返回 B；
     * 2) B 接管后仍在执行中（新租约尚未过期），迟到的 A 返回内容 A：因 execution_token 不匹配影响 0 行，随后 B 正常提交内容 B。
     */
    @Test
    void timeoutTakeoverPreventsLateWorkerFromOverwritingNewResult() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            // 场景 2A：A 超时 -> B 接管并提交 B -> A 迟到返回 A
            SongFixture song1 = createSongWithReference(REFERENCE_TEXT);
            LyricHttpResponse enqueued1 = getLyricHttp(song1.songId());
            assertEquals("pending", enqueued1.status());

            CountDownLatch aEntered = new CountDownLatch(1);
            CountDownLatch aRelease = new CountDownLatch(1);
            RecordingJobMapper mapperA = new RecordingJobMapper(realJobMapper);
            RecordingJobMapper mapperB = new RecordingJobMapper(realJobMapper);

            LyricGenerationServiceImpl workerA = createWorkerInstance(clock, mapperA.proxy(), (audio, ref, emb, attempt) -> {
                aEntered.countDown();
                assertTrue(aRelease.await(WAIT_SECONDS, TimeUnit.SECONDS));
                return new LyricWorkerResultDTO(true, CONTENT_A);
            });
            LyricGenerationServiceImpl workerB = createWorkerInstance(clock, mapperB.proxy(), (audio, ref, emb, attempt) ->
                    new LyricWorkerResultDTO(true, CONTENT_B));

            Future<?> aFuture = pool.submit(workerA::processNext);
            assertTrue(aEntered.await(WAIT_SECONDS, TimeUnit.SECONDS));

            JobRow afterClaimA = loadJobRow(song1.songId(), song1.audio().getVersion());
            assertEquals("running", afterClaimA.status());
            assertEquals(1, afterClaimA.attempts());
            String tokenA = afterClaimA.executionToken();
            assertNotNull(tokenA);

            // 控制 A 超时，B 在租约到期后接管并提交内容 B
            clock.setMillis(afterClaimA.leaseUntil());
            workerB.processNext();
            assertEquals(1, mapperB.lastClaimRows());
            assertEquals(1, mapperB.lastFinishRows());
            assertNotEquals(tokenA, mapperB.lastClaimToken());

            JobRow afterCommitB = loadJobRow(song1.songId(), song1.audio().getVersion());
            assertEquals("ready", afterCommitB.status());
            assertEquals(2, afterCommitB.attempts());
            assertNull(afterCommitB.executionToken());
            assertEquals(CONTENT_B, afterCommitB.lrcContent());

            // 放行迟到的 A 返回内容 A
            clock.advanceMillis(500);
            aRelease.countDown();
            aFuture.get(WAIT_SECONDS, TimeUnit.SECONDS);

            assertEquals(1, mapperA.finishRecords().size(), "迟到的 A 必须尝试写回一次");
            assertEquals(0, mapperA.lastFinishRows(), "迟到的 A 写回影响行数必须为 0");

            JobRow afterLateA = loadJobRow(song1.songId(), song1.audio().getVersion());
            assertEquals("ready", afterLateA.status());
            assertEquals(2, afterLateA.attempts());
            assertNull(afterLateA.executionToken());
            assertEquals(CONTENT_B, afterLateA.lrcContent(), "数据库必须保留内容 B，绝不能被内容 A 覆盖");

            SongLyricJob mapperRead = realJobMapper.find(song1.songId(), song1.audio().getVersion());
            assertEquals("ready", mapperRead.getStatus());
            assertEquals(CONTENT_B, mapperRead.getLrcContent());

            LyricHttpResponse httpAfterLateA = getLyricHttp(song1.songId());
            assertEquals("ready", httpAfterLateA.status());
            assertEquals(CONTENT_B, httpAfterLateA.lrc(), "GET /songs/{id}/lyric 最终必须返回内容 B");

            // 场景 2B：B 接管且仍在执行中（lease_until > now 为真），迟到的 A 返回内容 A -> 仍因 token 不匹配影响 0 行
            clock.setMillis(BASE_TIME_MS + 500_000L);
            SongFixture song2 = createSongWithReference(REFERENCE_TEXT);
            getLyricHttp(song2.songId());

            CountDownLatch a2Entered = new CountDownLatch(1);
            CountDownLatch a2Release = new CountDownLatch(1);
            CountDownLatch b2Entered = new CountDownLatch(1);
            CountDownLatch b2Release = new CountDownLatch(1);
            RecordingJobMapper mapperA2 = new RecordingJobMapper(realJobMapper);
            RecordingJobMapper mapperB2 = new RecordingJobMapper(realJobMapper);

            LyricGenerationServiceImpl workerA2 = createWorkerInstance(clock, mapperA2.proxy(), (audio, ref, emb, attempt) -> {
                a2Entered.countDown();
                assertTrue(a2Release.await(WAIT_SECONDS, TimeUnit.SECONDS));
                return new LyricWorkerResultDTO(true, CONTENT_A);
            });
            LyricGenerationServiceImpl workerB2 = createWorkerInstance(clock, mapperB2.proxy(), (audio, ref, emb, attempt) -> {
                b2Entered.countDown();
                assertTrue(b2Release.await(WAIT_SECONDS, TimeUnit.SECONDS));
                return new LyricWorkerResultDTO(true, CONTENT_B);
            });

            Future<?> a2Future = pool.submit(workerA2::processNext);
            assertTrue(a2Entered.await(WAIT_SECONDS, TimeUnit.SECONDS));
            JobRow a2Row = loadJobRow(song2.songId(), song2.audio().getVersion());

            clock.setMillis(a2Row.leaseUntil());
            Future<?> b2Future = pool.submit(workerB2::processNext);
            assertTrue(b2Entered.await(WAIT_SECONDS, TimeUnit.SECONDS));

            JobRow b2Running = loadJobRow(song2.songId(), song2.audio().getVersion());
            assertEquals("running", b2Running.status());
            assertEquals(2, b2Running.attempts());
            assertNotEquals(a2Row.executionToken(), b2Running.executionToken());

            // 此时 B 的租约远未到期（lease_until > now 为真），放行迟到的 A
            clock.advanceMillis(1_000L);
            assertTrue(b2Running.leaseUntil() > clock.millis());
            a2Release.countDown();
            a2Future.get(WAIT_SECONDS, TimeUnit.SECONDS);

            assertEquals(0, mapperA2.lastFinishRows(), "即使 B 仍在运行且 lease_until > now，旧 token 写回仍必须为 0 行");
            JobRow stillRunningB2 = loadJobRow(song2.songId(), song2.audio().getVersion());
            assertEquals("running", stillRunningB2.status());
            assertEquals(b2Running.executionToken(), stillRunningB2.executionToken());
            assertNull(stillRunningB2.lrcContent());

            b2Release.countDown();
            b2Future.get(WAIT_SECONDS, TimeUnit.SECONDS);
            assertEquals(1, mapperB2.lastFinishRows());

            LyricHttpResponse http2 = getLyricHttp(song2.songId());
            assertEquals("ready", http2.status());
            assertEquals(CONTENT_B, http2.lrc());

            // 场景 2C：A 超时后抛出超时异常（IOException），同样不能把 B 已提交的 ready 回退成 pending/failed
            clock.setMillis(BASE_TIME_MS + 900_000L);
            SongFixture song3 = createSongWithReference(REFERENCE_TEXT);
            getLyricHttp(song3.songId());

            CountDownLatch a3Entered = new CountDownLatch(1);
            CountDownLatch a3Release = new CountDownLatch(1);
            RecordingJobMapper mapperA3 = new RecordingJobMapper(realJobMapper);
            RecordingJobMapper mapperB3 = new RecordingJobMapper(realJobMapper);

            LyricGenerationServiceImpl workerA3 = createWorkerInstance(clock, mapperA3.proxy(), (audio, ref, emb, attempt) -> {
                a3Entered.countDown();
                assertTrue(a3Release.await(WAIT_SECONDS, TimeUnit.SECONDS));
                throw new IOException("simulated late timeout exception from A");
            });
            LyricGenerationServiceImpl workerB3 = createWorkerInstance(clock, mapperB3.proxy(), (audio, ref, emb, attempt) ->
                    new LyricWorkerResultDTO(true, CONTENT_B));

            Future<?> a3Future = pool.submit(workerA3::processNext);
            assertTrue(a3Entered.await(WAIT_SECONDS, TimeUnit.SECONDS));
            JobRow a3Row = loadJobRow(song3.songId(), song3.audio().getVersion());

            clock.setMillis(a3Row.leaseUntil());
            workerB3.processNext();
            assertEquals(1, mapperB3.lastClaimRows());
            assertEquals(1, mapperB3.lastFinishRows());

            clock.advanceMillis(500);
            a3Release.countDown();
            a3Future.get(WAIT_SECONDS, TimeUnit.SECONDS);

            assertEquals(0, mapperA3.lastFinishRows(), "迟到的 A 抛异常尝试 retry 写回影响行数也必须为 0");
            JobRow afterLateException = loadJobRow(song3.songId(), song3.audio().getVersion());
            assertEquals("ready", afterLateException.status());
            assertEquals(CONTENT_B, afterLateException.lrcContent());
            LyricHttpResponse http3 = getLyricHttp(song3.songId());
            assertEquals("ready", http3.status());
            assertEquals(CONTENT_B, http3.lrc());

            System.out.printf("[M02a-2-takeover] song1=%d state=pending->running(A,1)->running(B,2)->ready(B) " +
                            "B.claim=%d B.finish=%d lateA.finish=%d httpLrcMatchesB=%s; " +
                            "song2(whileBRunning)=%d lateA2.finish=%d B2.finish=%d; " +
                            "song3(lateTimeoutEx)=%d lateA3.finish=%d http3=%s%n",
                    song1.songId(), mapperB.lastClaimRows(), mapperB.lastFinishRows(),
                    mapperA.lastFinishRows(), CONTENT_B.equals(httpAfterLateA.lrc()),
                    song2.songId(), mapperA2.lastFinishRows(), mapperB2.lastFinishRows(),
                    song3.songId(), mapperA3.lastFinishRows(), http3.status());
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * 验收条件 3（子项 1）：音频在执行中被替换。
     * 旧版本任务写回 failed 且不发布旧歌词，随后 GET /songs/{id}/lyric 为新音频版本入队 pending 任务且不返回旧结果。
     */
    @Test
    void audioReplacedDuringExecutionFailsOldVersionAndEnqueuesNewVersion() throws Exception {
        SongFixture fixture = createSongWithReference(REFERENCE_TEXT);
        String versionV1 = fixture.audio().getVersion();
        assertEquals("pending", getLyricHttp(fixture.songId()).status());

        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        RecordingJobMapper mapperA = new RecordingJobMapper(realJobMapper);

        LyricGenerationServiceImpl workerA = createWorkerInstance(clock, mapperA.proxy(), (audio, ref, emb, attempt) -> {
            entered.countDown();
            assertTrue(release.await(WAIT_SECONDS, TimeUnit.SECONDS));
            return new LyricWorkerResultDTO(true, CONTENT_A);
        });

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<?> workerFuture = pool.submit(workerA::processNext);
            assertTrue(entered.await(WAIT_SECONDS, TimeUnit.SECONDS));

            // 执行期间替换音频内容并更新修改时间，确保 audioVersion 变化
            Files.writeString(fixture.audioPath(), "replaced-audio-payload-v2-longer-content", StandardCharsets.UTF_8);
            Files.setLastModifiedTime(fixture.audioPath(),
                    FileTime.fromMillis(System.currentTimeMillis() + 5_000L));
            AudioVersionDTO audioV2 = lyricAudioService.resolve(fixture.songId());
            assertNotNull(audioV2);
            assertNotEquals(versionV1, audioV2.getVersion(), "替换音频后版本号必须变化");

            release.countDown();
            workerFuture.get(WAIT_SECONDS, TimeUnit.SECONDS);

            assertEquals(1, mapperA.lastFinishRows(), "音频变更后旧任务应写回 failed（1 行）");
            JobRow oldRow = loadJobRow(fixture.songId(), versionV1);
            assertEquals("failed", oldRow.status());
            assertEquals(1, oldRow.attempts());
            assertNull(oldRow.executionToken());
            assertNull(oldRow.lrcContent());
            assertEquals(BASE_TIME_MS + FAILED_COOLDOWN_MS, oldRow.availableAt());

            SongLyricJob oldFind = realJobMapper.find(fixture.songId(), versionV1);
            assertEquals("failed", oldFind.getStatus());
            assertNull(oldFind.getLrcContent());

            // 播放器读取歌词：解析到 V2，自动入队新版本任务，绝不返回 V1 结果
            LyricHttpResponse afterReplace = getLyricHttp(fixture.songId());
            assertEquals("pending", afterReplace.status());
            assertEquals("", afterReplace.lrc());
            assertEquals(0, cacheService.putCount());

            JobRow newRow = loadJobRow(fixture.songId(), audioV2.getVersion());
            assertEquals("pending", newRow.status());
            assertEquals(0, newRow.attempts());
            assertNull(newRow.lrcContent());

            System.out.printf("[M02a-3-audio-replace] songId=%d v1=%s(failed,lrc=null) v2=%s(pending,attempts=0) http=(%s,'')%n",
                    fixture.songId(), versionV1.substring(0, 8), audioV2.getVersion().substring(0, 8), afterReplace.status());
        } finally {
            release.countDown();
            pool.shutdownNow();
        }
    }

    /**
     * 验收条件 3（子项 2 & 3）：Worker 异常重试 -> 达到 maxAttempts 后进入 failed（含冷却时间），
     * 冷却前手动强制重试不生效，冷却后可重新入队；全过程播放器不读取未发布内容。
     */
    @Test
    void workerExceptionsRetryThenFailWithCooldownAtMaxAttempts() throws Exception {
        SongFixture fixture = createSongWithReference(REFERENCE_TEXT);
        assertEquals("pending", getLyricHttp(fixture.songId()).status());

        RecordingJobMapper mapper = new RecordingJobMapper(realJobMapper);
        AtomicInteger callCount = new AtomicInteger();
        LyricGenerationServiceImpl worker = createWorkerInstance(clock, mapper.proxy(), (audio, ref, emb, attempt) -> {
            int n = callCount.incrementAndGet();
            throw new IOException("simulated worker crash #" + n);
        });

        // 第 1 次异常 -> pending + available_at = now + retryDelayMs
        worker.processNext();
        assertEquals(1, callCount.get());
        assertEquals(1, mapper.lastClaimRows());
        assertEquals(1, mapper.lastFinishRows());

        JobRow afterFirstFail = loadJobRow(fixture.songId(), fixture.audio().getVersion());
        assertEquals("pending", afterFirstFail.status());
        assertEquals(1, afterFirstFail.attempts());
        assertNull(afterFirstFail.executionToken());
        assertEquals(BASE_TIME_MS + RETRY_DELAY_MS, afterFirstFail.availableAt());

        LyricHttpResponse httpAfterFirst = getLyricHttp(fixture.songId());
        assertEquals("pending", httpAfterFirst.status());
        assertEquals("", httpAfterFirst.lrc());

        // 重试延迟前 1ms 不可领取
        clock.setMillis(afterFirstFail.availableAt() - 1);
        worker.processNext();
        assertEquals(1, callCount.get(), "未到 available_at 不应触发第 2 次重试");

        // 到达 available_at -> 第 2 次异常（attempt == maxAttempts）-> failed + 冷却时间
        clock.setMillis(afterFirstFail.availableAt());
        worker.processNext();
        assertEquals(2, callCount.get());
        assertEquals(1, mapper.lastClaimRows());
        assertEquals(1, mapper.lastFinishRows());

        JobRow afterSecondFail = loadJobRow(fixture.songId(), fixture.audio().getVersion());
        assertEquals("failed", afterSecondFail.status());
        assertEquals(2, afterSecondFail.attempts());
        assertNull(afterSecondFail.executionToken());
        assertEquals(BASE_TIME_MS + RETRY_DELAY_MS + FAILED_COOLDOWN_MS, afterSecondFail.availableAt());

        LyricHttpResponse httpAfterFailed = getLyricHttp(fixture.songId());
        assertEquals("failed", httpAfterFailed.status());
        assertEquals("", httpAfterFailed.lrc());
        assertEquals(0, cacheService.putCount());

        // 冷却期前 1ms 强制刷新不会重新入队；冷却期到点后可重新入队
        clock.setMillis(afterSecondFail.availableAt() - 1);
        assertEquals("failed", lyricService.refreshLyric(fixture.songId(), true).getStatus());
        clock.setMillis(afterSecondFail.availableAt());
        assertEquals("pending", lyricService.refreshLyric(fixture.songId(), true).getStatus());
        JobRow requeued = loadJobRow(fixture.songId(), fixture.audio().getVersion());
        assertEquals("pending", requeued.status());
        assertEquals(0, requeued.attempts());

        System.out.printf("[M02a-3-exception] songId=%d state=pending(0)->pending(1,delay=%dms)->failed(2,cooldown=%dms)->requeued(0) cachePuts=%d%n",
                fixture.songId(), RETRY_DELAY_MS, FAILED_COOLDOWN_MS, cacheService.putCount());
    }

    /**
     * 验收条件 3（子项 3 补充）：连续超时达到 maxAttempts 后，下一次调度通过 expire() 转入 failed 并带冷却，
     * 迟到的第 2 轮 worker 写回影响 0 行。
     */
    @Test
    void leaseExpiryAtMaxAttemptsTransitionsToFailedViaExpire() throws Exception {
        SongFixture fixture = createSongWithReference(REFERENCE_TEXT);
        assertEquals("pending", getLyricHttp(fixture.songId()).status());

        CountDownLatch a1Entered = new CountDownLatch(1);
        CountDownLatch a1Release = new CountDownLatch(1);
        CountDownLatch a2Entered = new CountDownLatch(1);
        CountDownLatch a2Release = new CountDownLatch(1);
        RecordingJobMapper mapper1 = new RecordingJobMapper(realJobMapper);
        RecordingJobMapper mapper2 = new RecordingJobMapper(realJobMapper);
        RecordingJobMapper sweeperMapper = new RecordingJobMapper(realJobMapper);

        LyricGenerationServiceImpl worker1 = createWorkerInstance(clock, mapper1.proxy(), (audio, ref, emb, attempt) -> {
            a1Entered.countDown();
            assertTrue(a1Release.await(WAIT_SECONDS, TimeUnit.SECONDS));
            return new LyricWorkerResultDTO(true, CONTENT_A);
        });
        LyricGenerationServiceImpl worker2 = createWorkerInstance(clock, mapper2.proxy(), (audio, ref, emb, attempt) -> {
            a2Entered.countDown();
            assertTrue(a2Release.await(WAIT_SECONDS, TimeUnit.SECONDS));
            return new LyricWorkerResultDTO(true, CONTENT_B);
        });
        LyricGenerationServiceImpl sweeper = createWorkerInstance(clock, sweeperMapper.proxy(), (audio, ref, emb, attempt) -> {
            fail("达到 maxAttempts 的到期任务不应被再次执行");
            return new LyricWorkerResultDTO(false, "");
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> f1 = pool.submit(worker1::processNext);
            assertTrue(a1Entered.await(WAIT_SECONDS, TimeUnit.SECONDS));
            JobRow r1 = loadJobRow(fixture.songId(), fixture.audio().getVersion());
            assertEquals(1, r1.attempts());

            // 第 1 轮超时 -> 第 2 轮接管并同样超时
            clock.setMillis(r1.leaseUntil());
            Future<?> f2 = pool.submit(worker2::processNext);
            assertTrue(a2Entered.await(WAIT_SECONDS, TimeUnit.SECONDS));
            JobRow r2 = loadJobRow(fixture.songId(), fixture.audio().getVersion());
            assertEquals(2, r2.attempts());

            // 第 2 轮租约到期 -> sweeper 的 claim 返回 0，调用 expire 转入 failed
            clock.setMillis(r2.leaseUntil());
            sweeper.processNext();
            assertEquals(0, sweeperMapper.lastClaimRows(), "attempts == maxAttempts 时 claim 必须返回 0");

            JobRow expired = loadJobRow(fixture.songId(), fixture.audio().getVersion());
            assertEquals("failed", expired.status());
            assertEquals(2, expired.attempts());
            assertNull(expired.executionToken());
            assertEquals(r2.leaseUntil() + FAILED_COOLDOWN_MS, expired.availableAt());
            assertNull(realJobMapper.next(r2.leaseUntil()));

            // 放行迟到的第 1、2 轮 worker，写回均必须为 0 行
            a1Release.countDown();
            a2Release.countDown();
            f1.get(WAIT_SECONDS, TimeUnit.SECONDS);
            f2.get(WAIT_SECONDS, TimeUnit.SECONDS);
            assertEquals(0, mapper1.lastFinishRows());
            assertEquals(0, mapper2.lastFinishRows());

            LyricHttpResponse http = getLyricHttp(fixture.songId());
            assertEquals("failed", http.status());
            assertEquals("", http.lrc());
            assertEquals(0, cacheService.putCount());

            System.out.printf("[M02a-3-expire] songId=%d state=running(1)->running(2)->failed(expired) " +
                            "sweeperClaim=0 lateFinish=(%d,%d) http=(%s,'')%n",
                    fixture.songId(), mapper1.lastFinishRows(), mapper2.lastFinishRows(), http.status());
        } finally {
            a1Release.countDown();
            a2Release.countDown();
            pool.shutdownNow();
        }
    }

    /**
     * 验收条件 3（子项 4）：校验失败（verified=false 或缺少逐行时间轴）及无参考文本草稿。
     * 核对 pending 重试与 review 待复核状态，且数据库虽留存草稿，但 SongLyricJobMapper.find 与 GET /songs/{id}/lyric 绝不泄露未发布草稿。
     */
    @Test
    void validationFailureTransitionsToRetryThenReviewAndPlayerNeverReadsDraft() throws Exception {
        // 子场景 A：有可信参考文本 -> 第 1 次校验失败(verified=false)进 pending 重试；第 2 次缺时间轴(verified=true 但校验不通过)进 review
        SongFixture withRef = createSongWithReference(REFERENCE_TEXT);
        assertEquals("pending", getLyricHttp(withRef.songId()).status());

        RecordingJobMapper mapperA = new RecordingJobMapper(realJobMapper);
        AtomicInteger attemptsA = new AtomicInteger();
        LyricGenerationServiceImpl workerA = createWorkerInstance(clock, mapperA.proxy(), (audio, ref, emb, attempt) -> {
            if (attemptsA.incrementAndGet() == 1) {
                return new LyricWorkerResultDTO(false, DRAFT_UNVERIFIED_1);
            }
            return new LyricWorkerResultDTO(true, DRAFT_MISSING_TIMINGS);
        });

        // 第 1 次：verified=false -> pending 重试，草稿落库但读路径屏蔽
        workerA.processNext();
        assertEquals(1, mapperA.lastFinishRows());
        JobRow afterAttempt1 = loadJobRow(withRef.songId(), withRef.audio().getVersion());
        assertEquals("pending", afterAttempt1.status());
        assertEquals(1, afterAttempt1.attempts());
        assertEquals(DRAFT_UNVERIFIED_1, afterAttempt1.lrcContent(), "原始表保留未发布草稿供排障/复核");
        assertEquals(BASE_TIME_MS + RETRY_DELAY_MS, afterAttempt1.availableAt());

        SongLyricJob maskedPending = realJobMapper.find(withRef.songId(), withRef.audio().getVersion());
        assertEquals("pending", maskedPending.getStatus());
        assertNull(maskedPending.getLrcContent(), "find() 必须屏蔽非 ready 状态的草稿");

        LyricHttpResponse httpPending = getLyricHttp(withRef.songId());
        assertEquals("pending", httpPending.status());
        assertEquals("", httpPending.lrc(), "播放器在 pending 状态绝不能读取未发布草稿");
        assertEquals(0, cacheService.putCount());

        // 第 2 次：缺少逐行时间轴 -> 达到 maxAttempts 转 review，草稿落库但读路径屏蔽
        clock.setMillis(afterAttempt1.availableAt());
        workerA.processNext();
        assertEquals(1, mapperA.lastFinishRows());
        JobRow afterAttempt2 = loadJobRow(withRef.songId(), withRef.audio().getVersion());
        assertEquals("review", afterAttempt2.status());
        assertEquals(2, afterAttempt2.attempts());
        assertNull(afterAttempt2.executionToken());
        assertEquals(DRAFT_MISSING_TIMINGS, afterAttempt2.lrcContent());

        SongLyricJob maskedReview = realJobMapper.find(withRef.songId(), withRef.audio().getVersion());
        assertEquals("review", maskedReview.getStatus());
        assertNull(maskedReview.getLrcContent(), "find() 必须屏蔽 review 状态的草稿");

        LyricHttpResponse httpReview = getLyricHttp(withRef.songId());
        assertEquals("review", httpReview.status());
        assertEquals("", httpReview.lrc(), "播放器在 review 状态绝不能读取未发布草稿");
        assertEquals(0, cacheService.putCount());

        // 子场景 B：无参考文本且返回非空草稿 -> 按现有规则第 1 次即直接进入 review，播放器不读取草稿
        clock.advanceMillis(1_000L);
        SongFixture noRef = createSongWithReference(null);
        assertEquals("pending", getLyricHttp(noRef.songId()).status());

        RecordingJobMapper mapperB = new RecordingJobMapper(realJobMapper);
        LyricGenerationServiceImpl workerB = createWorkerInstance(clock, mapperB.proxy(), (audio, ref, emb, attempt) ->
                new LyricWorkerResultDTO(false, DRAFT_UNVERIFIED_2));
        workerB.processNext();
        assertEquals(1, mapperB.lastFinishRows());

        JobRow noRefRow = loadJobRow(noRef.songId(), noRef.audio().getVersion());
        assertEquals("review", noRefRow.status());
        assertEquals(1, noRefRow.attempts());
        assertEquals(DRAFT_UNVERIFIED_2, noRefRow.lrcContent());

        SongLyricJob maskedNoRef = realJobMapper.find(noRef.songId(), noRef.audio().getVersion());
        assertEquals("review", maskedNoRef.getStatus());
        assertNull(maskedNoRef.getLrcContent());

        LyricHttpResponse httpNoRef = getLyricHttp(noRef.songId());
        assertEquals("review", httpNoRef.status());
        assertEquals("", httpNoRef.lrc());
        assertEquals(0, cacheService.putCount());

        System.out.printf("[M02a-3-validation] withRef=%d state=pending(0)->pending(1,draftMasked)->review(2,draftMasked); " +
                        "noRef=%d state=pending(0)->review(1,draftMasked); cachePuts=%d%n",
                withRef.songId(), noRef.songId(), cacheService.putCount());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_RABBIT_LYRIC_TEST", matches = "true")
    void rabbitRedeliveryTakesOverAndRejectsLateLyricWorkerResultDTO() throws Exception {
        SongFixture fixture = createSongWithReference(REFERENCE_TEXT);
        assertEquals("pending", getLyricHttp(fixture.songId()).status());

        String queueName = "music.lyric.takeover." + UUID.randomUUID();
        var rabbitOptions = props.getGeneration().getRabbit();
        rabbitOptions.setEnabled(true);
        rabbitOptions.setQueue(queueName);

        var factory = new CachingConnectionFactory("127.0.0.1",
                Integer.parseInt(System.getenv().getOrDefault("LYRIC_TEST_RABBIT_PORT", "5672")));
        factory.setUsername(System.getenv().getOrDefault("LYRIC_TEST_RABBIT_USER", "guest"));
        factory.setPassword(System.getenv().getOrDefault("LYRIC_TEST_RABBIT_PASSWORD", "guest"));
        factory.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        factory.setPublisherReturns(true);
        var admin = new RabbitAdmin(factory);
        var rabbit = new RabbitTemplate(factory);
        rabbit.setMandatory(true);

        var mapper = new RecordingJobMapper(realJobMapper);
        var oldWorkerStarted = new CountDownLatch(1);
        var releaseOldWorker = new CountDownLatch(1);
        var oldDeliveryFinished = new CountDownLatch(1);
        var replacementDeliveryFinished = new CountDownLatch(1);
        var deliveries = new AtomicInteger();
        var worker = createWorkerInstance(clock, mapper.proxy(), (audio, ref, emb, attempt) -> {
            if (attempt == 1) {
                oldWorkerStarted.countDown();
                assertTrue(releaseOldWorker.await(30, TimeUnit.SECONDS), "测试须显式恢复旧 Worker");
                return new LyricWorkerResultDTO(true, CONTENT_A);
            }
            return new LyricWorkerResultDTO(true, CONTENT_B);
        });
        var scheduler = new LyricRabbitScheduler(outboxMapper, rabbit, props, worker, clock);
        var listener = new SimpleMessageListenerContainer(factory);
        listener.setQueueNames(queueName);
        listener.setConcurrentConsumers(2);
        listener.setPrefetchCount(1);
        listener.setMessageListener((MessageListener) message -> {
            int delivery = deliveries.incrementAndGet();
            try {
                scheduler.consume(new String(message.getBody(), StandardCharsets.UTF_8));
            } finally {
                (delivery == 1 ? oldDeliveryFinished : replacementDeliveryFinished).countDown();
            }
        });

        try {
            assertEquals(queueName, admin.declareQueue(new Queue(queueName)));
            listener.afterPropertiesSet();
            listener.start();
            scheduler.publishDue();
            assertTrue(oldWorkerStarted.await(WAIT_SECONDS, TimeUnit.SECONDS));
            JobRow claimed = loadJobRow(fixture.songId(), fixture.audio().getVersion());
            assertEquals(1, claimed.attempts());
            assertNotNull(claimed.executionToken());
            clock.setMillis(claimed.leaseUntil() - 1);
            assertTrue(outboxMapper.due(clock.millis(), 10).isEmpty());
            scheduler.publishDue();
            assertEquals(claimed, loadJobRow(fixture.songId(), fixture.audio().getVersion()));
            assertEquals(List.of(new LyricJobDispatchDTO(claimed.id(), claimed.leaseUntil())),
                    outboxMapper.due(claimed.leaseUntil(), 10));

            clock.setMillis(claimed.leaseUntil());
            scheduler.publishDue();
            assertTrue(replacementDeliveryFinished.await(WAIT_SECONDS, TimeUnit.SECONDS));
            JobRow published = loadJobRow(fixture.songId(), fixture.audio().getVersion());
            assertEquals("ready", published.status());
            assertEquals(2, published.attempts());
            assertNotEquals(claimed.executionToken(), mapper.lastClaimToken());
            assertEquals(1, mapper.sumFinishRows());
            assertEquals(CONTENT_B, getLyricHttp(fixture.songId()).lrc());

            releaseOldWorker.countDown();
            assertTrue(oldDeliveryFinished.await(WAIT_SECONDS, TimeUnit.SECONDS));
            assertEquals(1, mapper.finishRecords().size(), "V2 的旧 Worker 应在校验阶段写入前退出");
            assertEquals(0, realJobMapper.finish(claimed.id(), claimed.executionToken(), clock.millis(),
                    "ready", 0, CONTENT_A, REFERENCE_TEXT, null));
            assertEquals(published, loadJobRow(fixture.songId(), fixture.audio().getVersion()));
            assertEquals(CONTENT_B, getLyricHttp(fixture.songId()).lrc());
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM lyric_job_outbox WHERE job_id = ?", Integer.class, claimed.id()));
            assertEquals(List.of("2:AUTO_PUBLISHED", "2:VALIDATING", "2:RECOGNIZING",
                            "2:PREPROCESSING", "1:RECOGNIZING", "1:PREPROCESSING", "0:QUEUED"),
                    stageMapper.latestStages(claimed.id()).stream()
                            .map(row -> row.getAttempt() + ":" + row.getStage()).toList());
            System.out.printf("[3.3-v2] deliveries=%d attempts=%d acceptedFinishes=%d staleFinishRows=0 outboxRows=0%n",
                    deliveries.get(), published.attempts(), mapper.sumFinishRows());
        } finally {
            releaseOldWorker.countDown();
            try {
                listener.destroy();
                admin.deleteQueue(queueName);
            } finally {
                factory.destroy();
                rabbitOptions.setEnabled(false);
            }
        }
    }

    private SongFixture createSongWithReference(String rawReference) throws IOException {
        String filename = "m02a_" + UUID.randomUUID().toString().replace("-", "") + ".mp3";
        Path audioPath = tempMusicDir.resolve(filename);
        Files.writeString(audioPath, "dummy-audio-v1-" + filename, StandardCharsets.UTF_8);

        Song song = new Song();
        song.setName("M02a测试歌曲_" + filename.substring(5, 13));
        song.setArtist("测试歌手");
        song.setAlbum("测试专辑");
        song.setUrl("/uploads/music/" + filename);
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.ONLINE);
        song.setModerationStatus(SongModerationStatus.NORMAL);
        songMapper.insert(song);
        createdSongIds.add(song.getId());

        if (rawReference != null) {
            SongLyric lyric = new SongLyric();
            lyric.setSongId(song.getId());
            lyric.setRawContent(rawReference);
            lyric.setSource(LyricConstants.MANUAL);
            lyric.setLyricOffset(0.0);
            songLyricMapper.insert(lyric);
        }

        AudioVersionDTO audio = lyricAudioService.resolve(song.getId());
        assertNotNull(audio, "临时音频必须可解析");
        return new SongFixture(song.getId(), audioPath, audio);
    }

    private LyricGenerationServiceImpl createWorkerInstance(Clock workerClock,
                                                            SongLyricJobMapper jobMapper,
                                                            LyricWorker workerFn) {
        LyricGenerationServiceImpl instance = new LyricGenerationServiceImpl();
        ReflectionTestUtils.setField(instance, "songLyricJobMapper", jobMapper);
        ReflectionTestUtils.setField(instance, "lyricJobStageMapper", stageMapper);
        ReflectionTestUtils.setField(instance, "songLyricMapper", songLyricMapper);
        ReflectionTestUtils.setField(instance, "lyricAudioService", lyricAudioService);
        ReflectionTestUtils.setField(instance, "lyricProperties", props);
        ReflectionTestUtils.setField(instance, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(instance, "redisTemplate", redisTemplate);
        ReflectionTestUtils.setField(instance, "clock", workerClock);
        ReflectionTestUtils.setField(instance, "worker", workerFn);
        return instance;
    }

    private LyricHttpResponse getLyricHttp(Long songId) throws Exception {
        MvcResult result = mockMvc.perform(get("/songs/{id}/lyric", songId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.songId").value(songId))
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode data = objectMapper.readTree(body).path("data");
        return new LyricHttpResponse(
                data.path("songId").asLong(),
                data.path("status").isNull() ? null : data.path("status").asText(),
                data.path("lrc").asText(),
                body);
    }

    private JobRow loadJobRow(Long songId, String audioVersion) {
        return jdbc.queryForObject("""
                        SELECT id, song_id, audio_version, status, attempts, available_at, lease_until,
                               execution_token, reference_text, lrc_content
                        FROM song_lyric_job
                        WHERE song_id = ? AND audio_version = ?
                        """,
                (rs, rowNum) -> new JobRow(
                        rs.getLong("id"),
                        rs.getLong("song_id"),
                        rs.getString("audio_version"),
                        rs.getString("status"),
                        rs.getInt("attempts"),
                        rs.getLong("available_at"),
                        rs.getLong("lease_until"),
                        rs.getString("execution_token"),
                        rs.getString("reference_text"),
                        rs.getString("lrc_content")),
                songId, audioVersion);
    }

    private record SongFixture(Long songId, Path audioPath, AudioVersionDTO audio) {
    }

    private record LyricHttpResponse(Long songId, String status, String lrc, String rawJson) {
    }

    private record JobRow(Long id, Long songId, String audioVersion, String status, int attempts,
                          long availableAt, long leaseUntil, String executionToken,
                          String referenceText, String lrcContent) {
    }

    private record ClaimRecord(Long id, String token, long now, long lease, int previousAttempts, int max, int rows) {
    }

    private record FinishRecord(Long id, String token, long now, String status, long available, int rows) {
    }

    private static final class RecordingJobMapper {
        private final SongLyricJobMapper proxy;
        private final List<ClaimRecord> claims = new CopyOnWriteArrayList<>();
        private final List<FinishRecord> finishes = new CopyOnWriteArrayList<>();

        RecordingJobMapper(SongLyricJobMapper delegate) {
            this.proxy = (SongLyricJobMapper) Proxy.newProxyInstance(
                    SongLyricJobMapper.class.getClassLoader(),
                    new Class<?>[]{SongLyricJobMapper.class},
                    (p, method, args) -> {
                        Object result = method.invoke(delegate, args);
                        if ("claim".equals(method.getName()) && args != null) {
                            claims.add(new ClaimRecord(
                                    (Long) args[0], (String) args[1], (Long) args[2],
                                    (Long) args[3], (Integer) args[4], (Integer) args[5], (Integer) result));
                        } else if ("finish".equals(method.getName()) && args != null) {
                            finishes.add(new FinishRecord(
                                    (Long) args[0], (String) args[1], (Long) args[2],
                                    (String) args[3], (Long) args[4], (Integer) result));
                        }
                        return result;
                    });
        }

        SongLyricJobMapper proxy() {
            return proxy;
        }

        int sumClaimRows() {
            return claims.stream().mapToInt(ClaimRecord::rows).sum();
        }

        int sumFinishRows() {
            return finishes.stream().mapToInt(FinishRecord::rows).sum();
        }

        int lastClaimRows() {
            assertFalse(claims.isEmpty(), "预期至少有一次 claim 调用");
            return claims.get(claims.size() - 1).rows();
        }

        String lastClaimToken() {
            assertFalse(claims.isEmpty(), "预期至少有一次 claim 调用");
            return claims.get(claims.size() - 1).token();
        }

        int lastFinishRows() {
            assertFalse(finishes.isEmpty(), "预期至少有一次 finish 调用");
            return finishes.get(finishes.size() - 1).rows();
        }

        List<FinishRecord> finishRecords() {
            return finishes;
        }
    }

    private static final class MutableClock extends Clock {
        private final AtomicLong millis;

        MutableClock(long initialMillis) {
            this.millis = new AtomicLong(initialMillis);
        }

        void setMillis(long value) {
            millis.set(value);
        }

        void advanceMillis(long delta) {
            millis.addAndGet(delta);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }

        @Override
        public long millis() {
            return millis.get();
        }
    }

    static final class RecordingCacheService implements LyricCacheService {
        private final Map<String, String> store = new ConcurrentHashMap<>();
        private final AtomicInteger puts = new AtomicInteger();

        @Override
        public String get(String key) {
            return store.get(key);
        }

        @Override
        public void put(String key, String value, long timeout, TimeUnit unit) {
            puts.incrementAndGet();
            store.put(key, value);
        }

        @Override
        public void evict(String key) {
            store.remove(key);
        }

        int putCount() {
            return puts.get();
        }

        void clear() {
            store.clear();
            puts.set(0);
        }
    }

    @Configuration
    @EnableTransactionManagement
    @MapperScan(basePackageClasses = SongLyricJobMapper.class)
    static class TestConfig {

        @Bean
        DataSource dataSource(Environment environment) {
            String url = environment.getRequiredProperty("spring.datasource.url");
            int port = environment.getProperty("LYRIC_TEST_MYSQL_PORT", Integer.class, 3306);
            String localTestUrl = "jdbc:mysql://localhost:" + port + "/music?";
            if (port < 1 || port > 65535 || !url.startsWith(localTestUrl)) {
                throw new IllegalStateException("歌词任务数据库测试仅允许连接本机指定端口的 music 库");
            }
            return new DriverManagerDataSource(url,
                    environment.getRequiredProperty("spring.datasource.username"),
                    environment.getRequiredProperty("spring.datasource.password"));
        }

        @Bean
        SqlSessionFactory sqlSessionFactory(DataSource source) throws Exception {
            MybatisConfiguration configuration = new MybatisConfiguration();
            configuration.setMapUnderscoreToCamelCase(true);
            MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(source);
            factory.setConfiguration(configuration);
            factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:/mapper/**/*.xml"));
            return factory.getObject();
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource source) {
            return new DataSourceTransactionManager(source);
        }

        @Bean
        JdbcTemplate jdbcTemplate(DataSource source) {
            return new JdbcTemplate(source);
        }

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        LyricProperties lyricProperties() {
            return new LyricProperties();
        }

        /** 桩 Redis：放行入队限流检查，避免数据库状态机测试受本机 Redis 状态干扰。 */
        @SuppressWarnings("unchecked")
        @Bean
        RedisTemplate<String, String> redisTemplate() {
            RedisTemplate<String, String> template = mock(RedisTemplate.class);
            when(template.opsForValue()).thenReturn(mock(ValueOperations.class));
            when(template.execute(any(RedisScript.class), anyList(), any(), any(), any())).thenReturn(1L);
            return template;
        }

        @Bean
        RecordingCacheService lyricCacheService() {
            return new RecordingCacheService();
        }

        @Bean
        LyricAudioService lyricAudioService() {
            return new LyricAudioServiceImpl();
        }

        @Bean
        LyricGenerationServiceImpl lyricGenerationService() {
            return new LyricGenerationServiceImpl();
        }

        @Bean
        LyricService lyricService() {
            return new LyricServiceImpl();
        }

        @Bean
        com.example.firstspringboot.service.LyricEditorialService editorialService() {
            return org.mockito.Mockito.mock(com.example.firstspringboot.service.LyricEditorialService.class);
        }

        @Bean
        LyricController lyricController() {
            return new LyricController();
        }
    }
}
