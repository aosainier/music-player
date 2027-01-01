package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.common.SongPlayRecorded;
import com.example.firstspringboot.common.TimeConstants;
import com.example.firstspringboot.dto.PlayReportDTO;
import com.example.firstspringboot.dto.SongPlayHourDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongPlayEvent;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongPlayEventMapper;
import com.example.firstspringboot.mapper.SongPlaySessionMapper;
import com.example.firstspringboot.service.SongPlayService;
import com.example.firstspringboot.utils.SongVisibilityUtil;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

@Slf4j
@Service("songPlayService")
@NoArgsConstructor
@AllArgsConstructor
public class SongPlayServiceImpl implements SongPlayService {
    private static final Duration DEDUP_WINDOW = Duration.ofMinutes(5);
    private static final RedisScript<Long> RELEASE_RESERVATION = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    @Resource
    private SongMapper songMapper;

    @Resource
    private SongPlayEventMapper songPlayEventMapper;

    @Resource
    private RedisTemplate<String, String> redisTemplate;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private ApplicationEventPublisher applicationEventPublisher;

    @Resource
    private SongPlaySessionMapper songPlaySessionMapper;

    /** 重听片段可以使累计时长超过歌曲长度。仅保存个人进度，不参与排行榜计数。 */
    @Transactional
    @Override
    public void saveProgress(PlayReportDTO progress, Long userId) {
        if (progress.getPlayDuration() <= 0 || progress.getPlayDuration() > Duration.ofDays(1).toSeconds()) {
            throw new IllegalArgumentException("单次播放累计时长应在 1 至 86400 秒之间");
        }
        if (!SongVisibilityUtil.isPubliclyVisible(songMapper.selectById(progress.getSongId()))) {
            throw new BusinessException("歌曲不存在或不可播放");
        }
        Instant now = Instant.now();
        songPlaySessionMapper.saveProgress(userId, progress.getEventId(), progress.getSongId(), progress.getPlayDuration(),
                localTime(now.toEpochMilli()).truncatedTo(ChronoUnit.SECONDS));
        if (progress.getListeningHours() == null) return;
        // 同一会话的累计进度写入已锁定会话行。迟到的小快照不能覆盖已拆分的时长。
        if (!progress.getPlayDuration().equals(songPlaySessionMapper.currentDuration(userId, progress.getEventId(), progress.getSongId()))) {
            return;
        }
        var previous = new TreeMap<LocalDateTime, SongPlayHourDTO>();
        for (var prior : songPlaySessionMapper.hours(userId, progress.getEventId())) previous.put(prior.getStart(), prior);
        var hours = new TreeMap<LocalDateTime, SongPlayHourDTO>();
        long total = 0;
        for (var part : progress.getListeningHours()) {
            long start = part.getHourStart();
            if (start % 3_600_000 != 0 || start < 0
                    || start > part.getLastPlayedAt() || part.getLastPlayedAt() > now.plusSeconds(300).toEpochMilli()
                    || part.getLastPlayedAt() - start >= 3_600_000 || part.getSeconds() <= 0) {
                throw new IllegalArgumentException("听歌时段或播放时间无效");
            }
            var hour = new SongPlayHourDTO(localTime(start), part.getSeconds(), localTime(part.getLastPlayedAt()));
            // 长暂停后，允许累计快照原样携带已入库的旧时段。
            if (start < now.minus(Duration.ofDays(8)).toEpochMilli() && !hour.equals(previous.get(hour.getStart()))) {
                throw new IllegalArgumentException("新增或修改的听歌时段超出补报期限");
            }
            if (hours.put(hour.getStart(), hour) != null) throw new IllegalArgumentException("听歌时段重复");
            total += part.getSeconds();
        }
        if (total != progress.getPlayDuration()) throw new IllegalArgumentException("分时统计和累计时长不一致");
        for (var prior : previous.values()) {
            var next = hours.get(prior.getStart());
            if (next == null || next.getSeconds() < prior.getSeconds() || next.getLastPlayedAt().isBefore(prior.getLastPlayedAt())) {
                throw new IllegalArgumentException("历史时段进度不能回退");
            }
        }
        songPlaySessionMapper.saveHours(userId, progress.getEventId(), progress.getSongId(), List.copyOf(hours.values()));
    }

    private static LocalDateTime localTime(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), TimeConstants.ZONE);
    }

    @Override
    public void report(PlayReportDTO report, Long userId, String clientIp) {
        int duration = report.getSongDuration();
        boolean effective = duration >= 60 ? report.getPlayDuration() >= 30 : 2L * report.getPlayDuration() >= duration;
        if (!effective) {
            return;
        }
        if (songPlayEventMapper.exists(new LambdaQueryWrapper<SongPlayEvent>()
                .eq(SongPlayEvent::getEventId, report.getEventId()))) {
            return;
        }
        if (songMapper.selectById(report.getSongId()) == null) {
            throw new BusinessException("歌曲不存在");
        }

        String key = "play:dedup:" + (userId == null ? clientIp : userId) + ":" + report.getSongId();
        String token = UUID.randomUUID().toString();
        if (!Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(key, token, DEDUP_WINDOW))) {
            return;
        }

        boolean committed = false;
        try {
            transactionTemplate.executeWithoutResult(status -> recordPlay(report, userId));
            committed = true;
        } catch (DuplicateKeyException e) {
            // 另一请求已写入相同事件，由数据库唯一索引兜底。
        } finally {
            if (!committed) {
                releaseReservation(key, token);
            }
        }
    }

    private void recordPlay(PlayReportDTO report, Long userId) {
        LocalDateTime playedAt = LocalDateTime.now(TimeConstants.ZONE).truncatedTo(ChronoUnit.SECONDS);
        SongPlayEvent event = new SongPlayEvent();
        event.setEventId(report.getEventId());
        event.setSongId(report.getSongId());
        event.setUserId(userId);
        event.setPlayDuration(report.getPlayDuration());
        event.setCreatedAt(playedAt);
        songPlayEventMapper.insert(event);

        int updated = songMapper.update(null, new LambdaUpdateWrapper<Song>()
                .eq(Song::getId, report.getSongId())
                .setSql("play_count = play_count + 1"));
        if (updated != 1) {
            throw new BusinessException("歌曲不存在");
        }
        applicationEventPublisher.publishEvent(new SongPlayRecorded(report.getSongId(), playedAt.toLocalDate()));
    }

    private void releaseReservation(String key, String token) {
        try {
            redisTemplate.execute(RELEASE_RESERVATION, List.of(key), token);
        } catch (RuntimeException e) {
            log.warn("播放防刷标记释放失败，等待 Redis 自动过期", e);
        }
    }
}
