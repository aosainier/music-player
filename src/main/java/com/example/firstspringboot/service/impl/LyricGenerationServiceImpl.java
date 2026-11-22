package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.common.LoginRedisScripts;
import com.example.firstspringboot.common.LyricSourceRank;
import com.example.firstspringboot.common.RedisKeyConstants;
import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.entity.SongLyricJob;
import com.example.firstspringboot.mapper.SongLyricJobMapper;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.service.LyricAudioService;
import com.example.firstspringboot.service.LyricAudioService.AudioVersion;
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
import java.util.Collections;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
public class LyricGenerationServiceImpl implements LyricGenerationService {
    public static final String PENDING = "pending";
    public static final String RUNNING = "running";
    private static final String FAILED = "failed";
    private static final long LEASE_MARGIN_SECONDS = 60;

    @Resource
    private SongLyricJobMapper jobMapper;
    @Resource
    private SongLyricMapper songLyricMapper;
    @Resource
    private LyricAudioService lyricAudioService;
    @Resource
    private LyricProperties props;
    @Resource
    private ObjectMapper objectMapper;
    @Resource
    private RedisTemplate<String, String> redisTemplate;

    @Override
    public SongLyricJob findOrEnqueue(Long songId, AudioVersion audio, String reference, boolean retryFailed) {
        SongLyricJob job = jobMapper.find(songId, audio.version());
        if (job == null) {
            if (!acquireEnqueueBudget(songId)) {
                return null;
            }
            jobMapper.enqueue(songId, audio.version());
            job = jobMapper.find(songId, audio.version());
        }
        if (job != null && !reference.isBlank() && !reference.equals(job.getReferenceText())
                && (REVIEW.equals(job.getStatus()) || READY.equals(job.getStatus()))) {
            jobMapper.requeueForReference(job.getId(), reference);
            job = jobMapper.find(songId, audio.version());
        } else if (job != null && retryFailed && FAILED.equals(job.getStatus())) {
            jobMapper.requeueFailed(job.getId(), System.currentTimeMillis());
            job = jobMapper.find(songId, audio.version());
        }
        return job;
    }

    @Override
    public String trustedReference(SongLyric lyric) {
        if (lyric == null || !LyricSourceRank.MANUAL.equals(lyric.getSource())) {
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
        int limit = props.getGeneration().getEnqueueIpHourlyLimit();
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

    @Scheduled(fixedDelayString = "${lyric.generation.poll-delay-ms:2000}")
    public void processNext() {
        var config = props.getGeneration();
        if (!config.isEnabled()) {
            return;
        }
        long now = System.currentTimeMillis();
        SongLyricJob job = jobMapper.next(now);
        if (job == null) {
            return;
        }
        String token = UUID.randomUUID().toString();
        long lease = now + TimeUnit.SECONDS.toMillis(config.getTimeoutSeconds() + LEASE_MARGIN_SECONDS);
        if (jobMapper.claim(job.getId(), token, now, lease, job.getAttempts(), config.getMaxAttempts()) == 0) {
            jobMapper.expire(job.getId(), now, config.getMaxAttempts(), failedRetryAfter(now));
            return;
        }

        int attempt = job.getAttempts() + 1;
        try {
            AudioVersion audio = lyricAudioService.resolve(job.getSongId());
            if (audio == null || !audio.version().equals(job.getAudioVersion())) {
                finish(job, token, FAILED, null, null, 0);
                return;
            }
            SongLyric stored = songLyricMapper.selectById(job.getSongId());
            String reference = trustedReference(stored);
            if (stored != null && LrcUtil.hasConflictingText(stored.getLrcContent(), reference)) {
                // 保存空参考，人工解决冲突后可按确认的文本重新入队。
                finish(job, token, REVIEW, null, "", 0);
                return;
            }
            String embedded = Id3LyricParser.readLyrics(audio.path().toFile());
            WorkerResult result = runPython(audio.path(), reference, embedded, attempt);
            AudioVersion current = lyricAudioService.resolve(job.getSongId());
            if (!Objects.equals(audio, current)) {
                finish(job, token, FAILED, null, null, 0);
                return;
            }
            if (result.verified() && !reference.isBlank() && LrcUtil.hasTimingsForAllLines(result.lrc())) {
                finish(job, token, READY, result.lrc(), reference, 0);
            } else if (attempt < config.getMaxAttempts()
                    && (!reference.isBlank() || result.lrc() == null || result.lrc().isBlank())) {
                retry(job, token, result.lrc(), reference);
            } else {
                finish(job, token, REVIEW, result.lrc(), reference, 0);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("歌曲 {} 第 {} 次歌词识别失败: {}", job.getSongId(), attempt, e.toString());
            if (attempt < config.getMaxAttempts()) {
                retry(job, token, null, null);
            } else {
                finish(job, token, FAILED, null, null, 0);
            }
        }
    }

    private void retry(SongLyricJob job, String token, String lrc, String reference) {
        long delay = TimeUnit.SECONDS.toMillis(props.getGeneration().getRetryDelaySeconds());
        finish(job, token, PENDING, lrc, reference, System.currentTimeMillis() + delay);
    }

    private void finish(SongLyricJob job, String token, String status, String lrc, String reference, long available) {
        long now = System.currentTimeMillis();
        jobMapper.finish(job.getId(), token, now, status,
                FAILED.equals(status) ? failedRetryAfter(now) : available, lrc, reference);
    }

    private long failedRetryAfter(long now) {
        return now + TimeUnit.SECONDS.toMillis(props.getGeneration().getFailedRetryCooldownSeconds());
    }

    private WorkerResult runPython(Path audio, String reference, String embedded, int attempt)
            throws IOException, InterruptedException {
        var config = props.getGeneration();
        Path work = Files.createTempDirectory("lyric-job-");
        Path request = work.resolve("request.json");
        Path response = work.resolve("response.json");
        Path diagnostics = work.resolve("diagnostics.log");
        try {
            String model = attempt == 1 ? config.getModel() : config.getRetryModel();
            objectMapper.writeValue(request.toFile(), new WorkerRequest(
                    audio.toString(), reference, embedded == null ? "" : embedded, model));
            ProcessBuilder builder = new ProcessBuilder(config.getPython(),
                    Path.of(config.getScript()).toAbsolutePath().toString(),
                    Path.of(config.getAlignmentDir()).toAbsolutePath().toString(),
                    request.toString(), response.toString());
            // 模型缓存目录必须显式传入：服务方式启动的 JVM 没有交互 shell 的环境变量，
            // 缺失时 worker 会在任务内现场下载模型（medium 约 1.5GB），300 秒超时内必然失败。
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
                    throw new IOException("Python 歌词识别超时");
                }
                if (process.exitValue() != 0) {
                    String output = Files.readString(diagnostics);
                    throw new IOException("Python 歌词识别退出: " + output.substring(Math.max(0, output.length() - 500)));
                }
            } finally {
                if (process.isAlive()) {
                    process.descendants().forEach(ProcessHandle::destroyForcibly);
                    process.destroyForcibly().waitFor();
                }
            }
            return objectMapper.readValue(response.toFile(), WorkerResult.class);
        } finally {
            Files.deleteIfExists(diagnostics);
            Files.deleteIfExists(response);
            Files.deleteIfExists(request);
            Files.deleteIfExists(work);
        }
    }

    private record WorkerRequest(String audio, String reference, String embedded, String model) {
    }

    private record WorkerResult(boolean verified, String lrc) {
    }
}
