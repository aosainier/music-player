package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.firstspringboot.utils.SongVisibilityUtil;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongRankType;
import com.example.firstspringboot.event.SongPlayRecorded;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.SongRankService;
import com.example.firstspringboot.vo.SongRankVO;
import com.example.firstspringboot.vo.SongVO;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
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
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service("songRankService")
@NoArgsConstructor
@AllArgsConstructor
public class SongRankServiceImpl implements SongRankService {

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

    @Resource
    private RedisTemplate<String, String> redisTemplate;

    @Resource
    private SongMapper songMapper;

    @Async
    @TransactionalEventListener
    @Override
    public void recordPlay(SongPlayRecorded event) {
        LocalDate day = event.day();
        List<String> keys = List.of(SongRankType.DAY.key(day), SongRankType.WEEK.key(day), SongRankType.MONTH.key(day));
        try {
            redisTemplate.execute(INCREMENT_RANKS, keys, event.songId().toString());
        } catch (DataAccessException e) {
            log.warn("有效播放已入库，Redis 榜单更新失败，歌曲ID {}", event.songId(), e);
        }
    }

    /** 播放次数排行榜前 20（仅公开歌曲，playCount 倒序，并列按 id 倒序稳定） */
    @Override
    public List<SongVO> ranking() {
        List<Song> songs = songMapper.selectList(
                SongVisibilityUtil.publicQuery()
                        .orderByDesc(Song::getPlayCount)
                        .orderByDesc(Song::getId)
                        .last("LIMIT 20")
        );
        return songs.stream().map(SongVO::from).toList();
    }

    @Override
    public List<SongRankVO> list(SongRankType type, int limit) {
        return list(type, limit, LocalDateTime.now(SongPlayRecorded.ZONE));
    }

    List<SongRankVO> list(SongRankType type, int limit, LocalDateTime now) {
        LocalDate day = now.toLocalDate();
        return switch (type) {
            case DAY, WEEK, MONTH -> rankedSongs(type.key(day), limit);
            case NEW -> newSongs(SongRankType.DAY.key(day), limit);
            case SURGE -> {
                List<SongRankVO> surge = rankedSongs(SongRankType.SURGE.key(day), limit);
                yield surge.isEmpty() ? rankedSongs(SongRankType.DAY.key(day), limit) : surge;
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
                .filter(SongVisibilityUtil::isPubliclyVisible)
                .collect(Collectors.toMap(Song::getId, Function.identity()));
        return scores.entrySet().stream()
                .filter(rank -> songs.containsKey(rank.getKey()))
                .map(rank -> new SongRankVO(SongVO.from(songs.get(rank.getKey())), rank.getValue()))
                .toList();
    }

    private List<SongRankVO> newSongs(String dayKey, int limit) {
        // 与 create_time 的数据库默认值使用相同的时区，并共用公开可见性规则过滤下架/封禁歌曲。
        List<Song> songs = songMapper.selectList(SongVisibilityUtil.applyPublicFilter(new LambdaQueryWrapper<Song>())
                .apply("create_time BETWEEN DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 30 DAY) AND CURRENT_TIMESTAMP"))
                .stream()
                .filter(SongVisibilityUtil::isPubliclyVisible)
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
}
