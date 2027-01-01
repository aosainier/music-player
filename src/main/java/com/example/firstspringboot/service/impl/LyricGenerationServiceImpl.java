package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.common.LoginRedisScripts;
import com.example.firstspringboot.common.LyricConstants;
import com.example.firstspringboot.common.RedisKeyConstants;
import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.dto.AudioVersionDTO;
import com.example.firstspringboot.dto.LyricWorkerRequestDTO;
import com.example.firstspringboot.dto.LyricWorkerResultDTO;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.mapper.LyricJobStageMapper;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.service.LyricAudioService;
import com.example.firstspringboot.service.LyricGenerationService;
import com.example.firstspringboot.utils.Id3LyricParser;
import com.example.firstspringboot.utils.LrcUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Collections;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Slf4j
@Service
public class LyricGenerationServiceImpl implements LyricGenerationService {
    public static final String PENDING = "pending";
    public static final String RUNNING = "running";
    private static final String FAILED = "failed";
    private static final long LEASE_MARGIN_SECONDS = 60;

    @Resource
    private SongLyricJobMapper songLyricJobMapper;

    @Resource
    private LyricJobStageMapper lyricJobStageMapper;

    @Resource
    private SongLyricMapper songLyricMapper;

    @Resource
    private LyricAudioService lyricAudioService;

    @Resource
    private LyricProperties lyricProperties;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private RedisTemplate<String, String> redisTemplate;

    private final AtomicLong nextPollAt = new AtomicLong();
    private Clock clock = Clock.systemUTC();
    private LyricWorker worker = this::runPython;

    @Override
    public SongLyricJob findOrEnqueue(Long songId, AudioVersionDTO audio, String reference, boolean retryFailed) {
        SongLyricJob job = songLyricJobMapper.find(songId, audio.getVersion());
        if (job == null) {
            if (!acquireEnqueueBudget(songId)) {
                return null;
            }
            songLyricJobMapper.enqueue(songId, audio.getVersion());
            nextPollAt.set(0);
            job = songLyricJobMapper.find(songId, audio.getVersion());
        }
        if (job != null && !reference.isBlank() && !reference.equals(job.getReferenceText())
                && !"MANUAL_REVIEW".equals(job.getFailureReason())
                && (LyricConstants.REVIEW.equals(job.getStatus()) || LyricConstants.READY.equals(job.getStatus()))) {
            songLyricJobMapper.requeueForReference(job.getId(), reference);
            nextPollAt.set(0);
            job = songLyricJobMapper.find(songId, audio.getVersion());
        } else if (job != null && retryFailed && FAILED.equals(job.getStatus())) {
            if (songLyricJobMapper.requeueFailed(job.getId(), clock.millis()) > 0) {
                nextPollAt.set(0);
            }
            job = songLyricJobMapper.find(songId, audio.getVersion());
        }
        return job;
    }

    @Override
    public SongLyricJob enqueueForNewSong(Long songId) {
        AudioVersionDTO audio = lyricAudioService.resolve(songId);
        if (audio == null) {
            return null;
        }
        songLyricJobMapper.enqueue(songId, audio.getVersion());
        nextPollAt.set(0);
        return songLyricJobMapper.find(songId, audio.getVersion());
    }

    @Override
    public String trustedReference(SongLyric lyric) {
        if (lyric == null || !LyricConstants.MANUAL.equals(lyric.getSource())) {
            return "";
        }
        String raw = lyric.getRawContent();
        return raw == null ? "" : raw.lines().map(String::strip)
                .filter(line -> !line.isEmpty()).collect(Collectors.joining("\n"));
    }

    /**
     * 新增任务入队前按 IP 滑动窗口限流：转写任务动辄占用 CPU 数分钟，
     * 匿名遍历歌曲刷入队是当前唯一的滥用面。超出额度直接放弃入队（返回 null，
     * 读路径呈现为"暂无歌词"），不抛错、不区分于正常无词状态。
     */
    private boolean acquireEnqueueBudget(Long songId) {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (!(attrs instanceof ServletRequestAttributes servletAttrs)) {
            return true; // 非 HTTP 上下文（内部调用/单测）不设限
        }
        int limit = lyricProperties.getGeneration().getEnqueueIpHourlyLimit();
        try {
            Long allowed = redisTemplate.execute(
                    LoginRedisScripts.RATE_LIMIT_SCRIPT,
                    Collections.singletonList(RedisKeyConstants.LYRIC_ENQUEUE_LIMIT
                            + servletAttrs.getRequest().getRemoteAddr()),
                    String.valueOf(TimeUnit.HOURS.toMillis(1)), String.valueOf(limit),
                    UUID.randomUUID().toString());
            if (allowed != null && allowed == 0L) {
                log.warn("IP {} 歌词任务入队超出每小时 {} 次限额，跳过歌曲 {}",
                        servletAttrs.getRequest().getRemoteAddr(), limit, songId);
                return false;
            }
        } catch (RuntimeException e) {
            // Redis 不可用时放行：限流器是保护性组件，故障不应阻断正常听歌体验。
            log.warn("歌词入队限流检查失败（本次放行）：{}", e.toString());
        }
        return true;
    }

    @Override
    @Scheduled(fixedDelayString = "${lyric.generation.poll-delay-ms:2000}")
    public void pollForJobs() {
        var config = lyricProperties.getGeneration();
        if (!config.isEnabled() || config.getRabbit().isEnabled()) {
            return;
        }
        long now = clock.millis();
        long scheduledAt = nextPollAt.get();
        // 查询前设置空闲间隔，避免在查询结束时覆盖并发入队发出的唤醒信号。
        if (now >= scheduledAt && nextPollAt.compareAndSet(scheduledAt, now + config.getIdlePollDelayMs())) {
            processNext();
        }
    }

    @Override
    public void processNext() {
        var config = lyricProperties.getGeneration();
        if (!config.isEnabled()) {
            return;
        }
        process(songLyricJobMapper.next(clock.millis()));
    }

    @Override
    public void processDispatchedJob(long jobId) {
        var config = lyricProperties.getGeneration();
        if (config.isEnabled() && config.getRabbit().isEnabled()) {
            process(songLyricJobMapper.findById(jobId));
        }
    }

    private void process(SongLyricJob job) {
        if (job == null) {
            return;
        }
        var config = lyricProperties.getGeneration();
        long now = clock.millis();
        nextPollAt.set(0);
        String token = UUID.randomUUID().toString();
        long lease = now + TimeUnit.SECONDS.toMillis(config.getTimeoutSeconds() + LEASE_MARGIN_SECONDS);
        if (songLyricJobMapper.claim(job.getId(), token, now, lease, job.getAttempts(), config.getMaxAttempts()) == 0) {
            songLyricJobMapper.expire(job.getId(), now, config.getMaxAttempts(), failedRetryAfter(now));
            return;
        }

        int attempt = job.getAttempts() + 1;
        try {
            AudioVersionDTO audio = lyricAudioService.resolve(job.getSongId());
            if (audio == null || !audio.getVersion().equals(job.getAudioVersion())) {
                fail(job, token, audio == null ? "AUDIO_UNAVAILABLE" : "AUDIO_CHANGED");
                return;
            }
            SongLyric stored = songLyricMapper.selectById(job.getSongId());
            String reference = trustedReference(stored);
            if (stored != null && LrcUtil.hasConflictingText(stored.getLrcContent(), reference)) {
                // 保存空参考，人工解决冲突后可按确认的文本重新入队。
                finish(job, token, LyricConstants.REVIEW, null, "", 0);
                return;
            }
            String embedded;
            LyricWorkerResultDTO result;
            try (var localAudio = lyricAudioService.materialize(job.getSongId(), audio)) {
                embedded = Id3LyricParser.readLyrics(localAudio.getPath().toFile());
                if (!recordStage(job, token, "RECOGNIZING")) {
                    return;
                }
                result = worker.run(localAudio.getPath(), reference, embedded, attempt);
            }
            if (!recordStage(job, token, "VALIDATING")) {
                return;
            }
            AudioVersionDTO current = lyricAudioService.resolve(job.getSongId());
            if (!Objects.equals(audio, current)) {
                fail(job, token, current == null ? "AUDIO_UNAVAILABLE" : "AUDIO_CHANGED");
                return;
            }
            if (result.isVerified() && !reference.isBlank() && LrcUtil.hasTimingsForAllLines(result.getLrc())) {
                finish(job, token, LyricConstants.READY, result.getLrc(), reference, 0);
            } else if (attempt < config.getMaxAttempts()
                    && (!reference.isBlank() || result.getLrc() == null || result.getLrc().isBlank())) {
                retry(job, token, result.getLrc(), reference);
            } else {
                finish(job, token, LyricConstants.REVIEW, result.getLrc(), reference, 0);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("歌曲 {} 第 {} 次歌词识别失败: {}", job.getSongId(), attempt, e.toString());
            String reason = e instanceof WorkerFailure failure ? failure.reason : "WORKER_ERROR";
            if (attempt < config.getMaxAttempts()) {
                retry(job, token, null, null, reason);
            } else {
                fail(job, token, reason);
            }
        }
    }

    private boolean recordStage(SongLyricJob job, String token, String stage) {
        return !lyricProperties.getGeneration().getRabbit().isEnabled()
                || lyricJobStageMapper.recordRunningStage(job.getId(), token, clock.millis(), stage) == 1;
    }

    private int retry(SongLyricJob job, String token, String lrc, String reference) {
        return retry(job, token, lrc, reference, null);
    }

    private int retry(SongLyricJob job, String token, String lrc, String reference, String reason) {
        long delay = TimeUnit.SECONDS.toMillis(lyricProperties.getGeneration().getRetryDelaySeconds());
        return finish(job, token, PENDING, lrc, reference, clock.millis() + delay, reason);
    }

    private int finish(SongLyricJob job, String token, String status, String lrc, String reference, long available) {
        return finish(job, token, status, lrc, reference, available, null);
    }

    private void fail(SongLyricJob job, String token, String reason) {
        finish(job, token, FAILED, null, null, failedRetryAfter(clock.millis()), reason);
    }

    private int finish(SongLyricJob job, String token, String status, String lrc, String reference,
                       long available, String failureReason) {
        long now = clock.millis();
        int updated = songLyricJobMapper.finish(job.getId(), token, now, status,
                available, lrc, reference, failureReason);
        if (updated == 0) {
            log.warn("歌曲 {} 任务 {} 写回状态 {} 被拒绝（租约已过期或已被其他 worker 接管）",
                    job.getSongId(), job.getId(), status);
        }
        return updated;
    }

    private long failedRetryAfter(long now) {
        return now + TimeUnit.SECONDS.toMillis(lyricProperties.getGeneration().getFailedRetryCooldownSeconds());
    }

    private LyricWorkerResultDTO runPython(Path audio, String reference, String embedded, int attempt)
            throws IOException, InterruptedException {
        var config = lyricProperties.getGeneration();
        Path work = Files.createTempDirectory("lyric-job-");
        Path request = work.resolve("request.json");
        Path response = work.resolve("response.json");
        Path diagnostics = work.resolve("diagnostics.log");
        try {
            String model = attempt == 1 ? config.getModel() : config.getRetryModel();
            objectMapper.writeValue(request.toFile(), new LyricWorkerRequestDTO(
                    audio.toString(), reference, embedded == null ? "" : embedded, model));
            ProcessBuilder builder = new ProcessBuilder(config.getPython(),
                    Path.of(config.getScript()).toAbsolutePath().toString(),
                    Path.of(config.getAlignmentDir()).toAbsolutePath().toString(),
                    request.toString(), response.toString());
            // 显式传入已配置的模型缓存目录，避免服务进程未继承交互终端的缓存设置。
            // 若 worker 找不到本地模型，首次下载也会占用本次任务的超时预算。
            if (!config.getHfHubCache().isBlank()) {
                builder.environment().put("HF_HUB_CACHE",
                        Path.of(config.getHfHubCache()).toAbsolutePath().toString());
            }
            Process process = builder
                    .redirectErrorStream(true)
                    .redirectOutput(diagnostics.toFile())
                    .start();
            try {
                if (!process.waitFor(config.getTimeoutSeconds(), TimeUnit.SECONDS)) {
                    throw new WorkerFailure("WORKER_TIMEOUT", "Python 歌词识别超时");
                }
                if (process.exitValue() != 0) {
                    String output = Files.readString(diagnostics);
                    throw new WorkerFailure("WORKER_EXIT",
                            "Python 歌词识别退出: " + output.substring(Math.max(0, output.length() - 500)));
                }
            } finally {
                if (process.isAlive()) {
                    process.descendants().forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly().waitFor();
                }
            }
            return objectMapper.readValue(response.toFile(), LyricWorkerResultDTO.class);
        } finally {
            Files.deleteIfExists(diagnostics);
            Files.deleteIfExists(response);
            Files.deleteIfExists(request);
            Files.deleteIfExists(work);
        }
    }

    @FunctionalInterface
    public interface LyricWorker {
        LyricWorkerResultDTO run(Path audio, String reference, String embedded, int attempt)
                throws IOException, InterruptedException;
    }

    private static final class WorkerFailure extends IOException {
        private final String reason;

        private WorkerFailure(String reason, String message) {
            super(message);
            this.reason = reason;
        }
    }
}
