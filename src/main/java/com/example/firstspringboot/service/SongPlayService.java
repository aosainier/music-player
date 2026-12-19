package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.dto.PlayReportDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongPlayEvent;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongPlayEventMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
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
