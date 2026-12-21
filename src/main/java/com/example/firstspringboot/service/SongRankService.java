package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.firstspringboot.common.SongVisibility;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.vo.SongRankVO;
import com.example.firstspringboot.vo.SongVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SongRankService {
    public enum Type { DAY, WEEK, MONTH, NEW, SURGE }

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("uuuuMM", Locale.ROOT);
    private static final RedisScript<Long> INCREMENT_RANKS = RedisScript.of("""
            local ttl = {1209600, 5184000, 15552000}
            local updated_at = redis.call('TIME')[1]
            for index, key in ipairs(KEYS) do
                if index > 1 and redis.call('EXISTS', key) == 0 then
                    redis.call('DEL', key .. ':restored')
                end
                redis.call('ZINCRBY', key, 1, ARGV[1])
                redis.call('EXPIRE', key, ttl[index])
            end
            redis.call('SET', KEYS[1] .. ':updated-at', updated_at, 'EX', ttl[1])
            return 1
            """, Long.class);

    private final RedisTemplate<String, String> redisTemplate;
    private final SongMapper songMapper;

    @Async
    @TransactionalEventListener
    public void recordPlay(SongPlayRecorded event) {
        LocalDate day = event.day();
        List<String> keys = List.of(key(Type.DAY, day), key(Type.WEEK, day), key(Type.MONTH, day));
        try {
            redisTemplate.execute(INCREMENT_RANKS, keys, event.songId().toString());
        } catch (DataAccessException e) {
            log.warn("有效播放已入库，Redis 榜单更新失败，歌曲ID {}", event.songId(), e);
        }
    }

    public List<SongRankVO> list(Type type, int limit) {
        return list(type, limit, LocalDateTime.now(SongPlayRecorded.ZONE));
    }

    List<SongRankVO> list(Type type, int limit, LocalDateTime now) {
        LocalDate day = now.toLocalDate();
        return switch (type) {
            case DAY, WEEK, MONTH -> rankedSongs(key(type, day), limit);
            case NEW -> newSongs(key(Type.DAY, day), limit);
            case SURGE -> {
                List<SongRankVO> surge = rankedSongs(key(Type.SURGE, day), limit);
                yield surge.isEmpty() ? rankedSongs(key(Type.DAY, day), limit) : surge;
            }
        };
    }

    private List<SongRankVO> rankedSongs(String key, int limit) {
        Set<TypedTuple<String>> ranks = redisTemplate.opsForZSet().reverseRangeWithScores(key, 0, limit - 1L);
        if (ranks == null || ranks.isEmpty()) {
            return List.of();
        }

        Map<Long, Double> scores = new LinkedHashMap<>();
        for (TypedTuple<String> rank : ranks) {
            Double score = rank.getScore();
            if (score != null && Double.isFinite(score)) {
                try {
                    scores.putIfAbsent(Long.valueOf(rank.getValue()), score);
                } catch (NumberFormatException e) {
                    // 忽略榜单中无法关联歌曲的成员。
                }
            }
        }
        if (scores.isEmpty()) {
            return List.of();
        }

        Map<Long, Song> songs = songMapper.selectByIds(scores.keySet()).stream()
                .filter(SongVisibility::isPubliclyVisible)
                .collect(Collectors.toMap(Song::getId, Function.identity()));
        return scores.entrySet().stream()
                .filter(rank -> songs.containsKey(rank.getKey()))
                .map(rank -> new SongRankVO(SongVO.from(songs.get(rank.getKey())), rank.getValue()))
                .toList();
    }

    private List<SongRankVO> newSongs(String dayKey, int limit) {
        // 与 create_time 的数据库默认值使用相同的时区，并共用公开可见性规则过滤下架/封禁歌曲。
        List<Song> songs = songMapper.selectList(SongVisibility.applyPublicFilter(new LambdaQueryWrapper<Song>())
                .apply("create_time BETWEEN DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 30 DAY) AND CURRENT_TIMESTAMP"))
                .stream()
                .filter(SongVisibility::isPubliclyVisible)
                .toList();
        if (songs.isEmpty()) {
            return List.of();
        }

        Object[] members = songs.stream().map(song -> song.getId().toString()).toArray();
        List<Double> scores = redisTemplate.opsForZSet().score(dayKey, members);
        Map<Long, Double> heat = new HashMap<>();
        if (scores != null) {
            for (int index = 0; index < scores.size(); index++) {
                Double score = scores.get(index);
                if (score != null && Double.isFinite(score)) {
                    heat.put(songs.get(index).getId(), score);
                }
            }
        }

        return songs.stream()
                .sorted(Comparator.comparingDouble((Song song) -> heat.getOrDefault(song.getId(), 0.0)).reversed()
                        .thenComparing(Song::getCreateTime, Comparator.reverseOrder())
                        .thenComparing(Song::getId, Comparator.reverseOrder()))
                .limit(limit)
                .map(song -> new SongRankVO(SongVO.from(song), heat.getOrDefault(song.getId(), 0.0)))
                .toList();
    }

    static String key(Type type, LocalDate day) {
        String period = switch (type) {
            case DAY, SURGE -> day.format(DateTimeFormatter.BASIC_ISO_DATE);
            case WEEK -> String.format(Locale.ROOT, "%04d%02d",
                    day.get(WeekFields.ISO.weekBasedYear()), day.get(WeekFields.ISO.weekOfWeekBasedYear()));
            case MONTH -> day.format(MONTH_FORMAT);
            case NEW -> throw new IllegalArgumentException("新歌榜使用日榜热度");
        };
        return "rank:song:" + type.name().toLowerCase(Locale.ROOT) + ":" + period;
    }
}
