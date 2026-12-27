package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.common.SongVisibility;
import com.example.firstspringboot.dto.PlayReportDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongPlayEvent;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongPlayEventMapper;
import com.example.firstspringboot.mapper.SongPlaySessionMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SongPlayService {
    private static final Duration DEDUP_WINDOW = Duration.ofMinutes(5);
    private static final RedisScript<Long> RELEASE_RESERVATION = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final SongMapper songMapper;
    private final SongPlayEventMapper songPlayEventMapper;
    private final RedisTemplate<String, String> redisTemplate;
    private final TransactionTemplate transactionTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final SongPlaySessionMapper sessions;

    /** 重听片段可以使累计时长超过歌曲长度。仅保存个人进度，不参与排行榜计数。 */
    @Transactional
    public void saveProgress(PlayReportDTO progress, Long userId) {
        if (progress.playDuration() <= 0 || progress.playDuration() > Duration.ofDays(1).toSeconds()) {
            throw new IllegalArgumentException("单次播放累计时长应在 1 至 86400 秒之间");
        }
        if (!SongVisibility.isPubliclyVisible(songMapper.selectById(progress.songId()))) {
            throw new BusinessException("歌曲不存在或不可播放");
        }
        Instant now = Instant.now();
        sessions.saveProgress(userId, progress.eventId(), progress.songId(), progress.playDuration(),
                localTime(now.toEpochMilli()).truncatedTo(ChronoUnit.SECONDS));
        if (progress.listeningHours() == null) return;
        // 同一会话的累计进度写入已锁定会话行。迟到的小快照不能覆盖已拆分的时长。
        if (!progress.playDuration().equals(sessions.currentDuration(userId, progress.eventId(), progress.songId()))) {
            return;
        }
        var previous = new TreeMap<LocalDateTime, SongPlaySessionMapper.Hour>();
        for (var prior : sessions.hours(userId, progress.eventId())) previous.put(prior.start(), prior);
        var hours = new TreeMap<LocalDateTime, SongPlaySessionMapper.Hour>();
        long total = 0;
        for (var part : progress.listeningHours()) {
            long start = part.hourStart();
            if (start % 3_600_000 != 0 || start < 0
                    || start > part.lastPlayedAt() || part.lastPlayedAt() > now.plusSeconds(300).toEpochMilli()
                    || part.lastPlayedAt() - start >= 3_600_000 || part.seconds() <= 0) {
                throw new IllegalArgumentException("听歌时段或播放时间无效");
            }
            var hour = new SongPlaySessionMapper.Hour(localTime(start), part.seconds(), localTime(part.lastPlayedAt()));
            // 长暂停后，允许累计快照原样携带已入库的旧时段。
            if (start < now.minus(Duration.ofDays(8)).toEpochMilli() && !hour.equals(previous.get(hour.start()))) {
                throw new IllegalArgumentException("新增或修改的听歌时段超出补报期限");
            }
            if (hours.put(hour.start(), hour) != null) throw new IllegalArgumentException("听歌时段重复");
            total += part.seconds();
        }
        if (total != progress.playDuration()) throw new IllegalArgumentException("分时统计和累计时长不一致");
        for (var prior : previous.values()) {
            var next = hours.get(prior.start());
            if (next == null || next.seconds() < prior.seconds() || next.lastPlayedAt().isBefore(prior.lastPlayedAt())) {
                throw new IllegalArgumentException("历史时段进度不能回退");
            }
        }
        sessions.saveHours(userId, progress.eventId(), progress.songId(), List.copyOf(hours.values()));
    }

    private static LocalDateTime localTime(long millis) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), SongPlayRecorded.ZONE);
    }

    public void report(PlayReportDTO report, Long userId, String clientIp) {
        int duration = report.songDuration();
        boolean effective = duration >= 60 ? report.playDuration() >= 30 : 2L * report.playDuration() >= duration;
        if (!effective) {
            return;
        }
        if (songPlayEventMapper.exists(new LambdaQueryWrapper<SongPlayEvent>()
                .eq(SongPlayEvent::getEventId, report.eventId()))) {
            return;
        }
        if (songMapper.selectById(report.songId()) == null) {
            throw new BusinessException("歌曲不存在");
        }

        String key = "play:dedup:" + (userId == null ? clientIp : userId) + ":" + report.songId();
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
        LocalDateTime playedAt = LocalDateTime.now(SongPlayRecorded.ZONE).truncatedTo(ChronoUnit.SECONDS);
        SongPlayEvent event = new SongPlayEvent();
        event.setEventId(report.eventId());
        event.setSongId(report.songId());
        event.setUserId(userId);
        event.setPlayDuration(report.playDuration());
        event.setCreatedAt(playedAt);
        songPlayEventMapper.insert(event);

        int updated = songMapper.update(null, new LambdaUpdateWrapper<Song>()
                .eq(Song::getId, report.songId())
                .setSql("play_count = play_count + 1"));
        if (updated != 1) {
            throw new BusinessException("歌曲不存在");
        }
        eventPublisher.publishEvent(new SongPlayRecorded(report.songId(), playedAt.toLocalDate()));
    }

    private void releaseReservation(String key, String token) {
        try {
            redisTemplate.execute(RELEASE_RESERVATION, List.of(key), token);
        } catch (RuntimeException e) {
            log.warn("播放防刷标记释放失败，等待 Redis 自动过期", e);
        }
    }
}
