package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.RankPlayCountDTO;
import com.example.firstspringboot.enums.DailyRestoreResult;
import com.example.firstspringboot.enums.SongRankType;
import com.example.firstspringboot.event.SongPlayRecorded;
import com.example.firstspringboot.mapper.SongPlayDailyStatsMapper;
import com.example.firstspringboot.service.SongRankMaintenance;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
@NoArgsConstructor
@AllArgsConstructor
@ConditionalOnProperty(name = "music.rank.maintenance.enabled", matchIfMissing = true)
public class SongRankMaintenanceImpl implements SongRankMaintenance {
    private static final Duration DAY_TTL = Duration.ofDays(14);
    private static final Duration WEEK_TTL = Duration.ofDays(60);
    private static final Duration MONTH_TTL = Duration.ofDays(180);
    private static final Duration SURGE_TTL = Duration.ofHours(48);

    private static final RedisScript<Long> REBUILD_MISSING = RedisScript.of("""
            local target = KEYS[1]
            if redis.call('EXISTS', target) ~= 0 then
                return 0
            end
            for i = 2, #ARGV, 2 do
                redis.call('ZADD', target, ARGV[i], ARGV[i + 1])
            end
            if redis.call('EXPIRE', target, ARGV[1]) == 1 then
                redis.call('SET', target .. ':updated-at', redis.call('TIME')[1], 'EX', ARGV[1])
                return 1
            end
            return 0
            """, Long.class);

    private static final RedisScript<Long> REBUILD_CURRENT_PERIOD = RedisScript.of("""
            local target, today, marker = KEYS[1], KEYS[2], KEYS[3]
            if tonumber(redis.call('TIME')[1]) >= tonumber(ARGV[#ARGV]) then
                return 0
            end
            if redis.call('EXISTS', target) ~= 0 then
                if redis.call('EXISTS', marker) ~= 0 or redis.call('EXISTS', today) == 0 then
                    return 0
                end
            end
            redis.call('DEL', target)
            for i = 2, #ARGV - 1, 2 do
                redis.call('ZADD', target, ARGV[i], ARGV[i + 1])
            end
            redis.call('ZUNIONSTORE', target, 2, target, today)
            if redis.call('EXPIRE', target, ARGV[1]) == 1 then
                redis.call('SET', marker, '1', 'EX', ARGV[1])
                return 1
            end
            return 0
            """, Long.class);

    private static final RedisScript<Long> REPLACE_SURGE = RedisScript.of("""
            redis.call('ZUNIONSTORE', KEYS[1], 2, KEYS[2], KEYS[3], 'WEIGHTS', 1, -1)
            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', 0)
            return redis.call('EXPIRE', KEYS[1], ARGV[1])
            """, Long.class);

    @Resource
    private SongPlayDailyStatsMapper songPlayDailyStatsMapper;

    @Resource
    private RedisTemplate<String, String> redisTemplate;

    @Scheduled(cron = "${music.rank.maintenance.daily-cron:0 10 0 * * *}", zone = SongPlayRecorded.ZONE_ID)
    @Override
    public void summarizeDaily() {
        summarizeDaily(LocalDate.now(SongPlayRecorded.ZONE));
    }

    void summarizeDaily(LocalDate today) {
        songPlayDailyStatsMapper.summarize(today.minusDays(2), today);
    }

    @Scheduled(cron = "${music.rank.maintenance.hourly-cron:0 15 * * * *}", zone = SongPlayRecorded.ZONE_ID)
    @Override
    public void refreshRanks() {
        LocalDate today = LocalDate.now(SongPlayRecorded.ZONE);
        try {
            restoreRecentRanks(today);
        } catch (DataAccessException e) {
            log.warn("检查排行榜缓存失败，将在下次调度重试", e);
        }
        calculateSurge(today);
    }

    @EventListener(ApplicationReadyEvent.class)
    @Override
    public void restoreOnStartup() {
        LocalDate today = LocalDate.now(SongPlayRecorded.ZONE);
        try {
            // 补齐停机期间错过的统计，覆盖本月、ISO 本周及日榜保留区间。
            songPlayDailyStatsMapper.summarize(today.minusDays(31), today);
            restoreRecentRanks(today);
            calculateSurge(today);
        } catch (DataAccessException e) {
            log.warn("启动时恢复排行榜失败，应用可继续启动", e);
        }
    }

    void calculateSurge(LocalDate today) {
        redisTemplate.execute(REPLACE_SURGE, List.of(SongRankType.SURGE.key(today),
                SongRankType.DAY.key(today), SongRankType.DAY.key(today.minusDays(1))),
                Long.toString(SURGE_TTL.toSeconds()));
    }

    /** 从指定日期的数据库汇总恢复缺失日榜。返回本次是否写入了 Redis。 */
    @Override
    public boolean rebuildRankFromDb(String date) {
        if (date == null || (date.length() != 8 && date.length() != 10)) {
            throw new IllegalArgumentException("日期格式须为 yyyy-MM-dd 或 yyyyMMdd");
        }
        LocalDate day;
        try {
            day = LocalDate.parse(date, date.length() == 8 ? DateTimeFormatter.BASIC_ISO_DATE
                    : DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("日期格式须为 yyyy-MM-dd 或 yyyyMMdd", e);
        }
        return rebuildDaily(day);
    }

    boolean rebuildDaily(LocalDate day) {
        return restoreDaily(day) == DailyRestoreResult.SUCCESS;
    }

    @Override
    public DailyRestoreResult restoreClosedDay(LocalDate day) {
        if (!day.isBefore(LocalDate.now(SongPlayRecorded.ZONE))) {
            throw new IllegalArgumentException("仅支持恢复已结束日期的榜单");
        }
        // 确保补齐停机期间尚未汇总的有效播放，由 SQL 幂等覆盖当日汇总。
        songPlayDailyStatsMapper.summarize(day, day.plusDays(1));
        return restoreDaily(day);
    }

    private DailyRestoreResult restoreDaily(LocalDate day) {
        String key = SongRankType.DAY.key(day);
        if (exists(key)) {
            return DailyRestoreResult.ALREADY_PRESENT;
        }
        List<RankPlayCountDTO> rows = songPlayDailyStatsMapper.sumPeriod(day, day.plusDays(1));
        if (rows.isEmpty()) {
            return DailyRestoreResult.EMPTY;
        }
        if (Long.valueOf(1).equals(redisTemplate.execute(REBUILD_MISSING, List.of(key),
                scoreArguments(DAY_TTL, rows)))) {
            return DailyRestoreResult.SUCCESS;
        }
        return DailyRestoreResult.ALREADY_PRESENT;
    }

    void restoreRecentRanks(LocalDate today) {
        for (int offset = 1; offset <= DAY_TTL.toDays(); offset++) {
            rebuildDaily(today.minusDays(offset));
        }
        String liveDay = SongRankType.DAY.key(today);
        restoreCurrentPeriod(SongRankType.WEEK.key(today), liveDay, WEEK_TTL,
                today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), today);
        restoreCurrentPeriod(SongRankType.MONTH.key(today), liveDay, MONTH_TTL,
                today.withDayOfMonth(1), today);
    }

    private void restoreCurrentPeriod(String target, String liveDay, Duration ttl, LocalDate start, LocalDate today) {
        String marker = target + ":restored";
        if (exists(target) && (exists(marker) || !exists(liveDay))) {
            return;
        }
        List<RankPlayCountDTO> rows = List.of();
        if (start.isBefore(today)) {
            // 先补齐已结束日期，再与 Redis 中的实时日榜原子合并。
            songPlayDailyStatsMapper.summarize(start, today);
            rows = songPlayDailyStatsMapper.sumPeriod(start, today);
        }
        String midnight = Long.toString(today.plusDays(1).atStartOfDay(SongPlayRecorded.ZONE).toEpochSecond());
        redisTemplate.execute(REBUILD_CURRENT_PERIOD, List.of(target, liveDay, marker),
                scoreArguments(ttl, rows, midnight));
    }

    private boolean exists(String key) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    private static Object[] scoreArguments(Duration ttl, List<RankPlayCountDTO> rows, String... suffix) {
        List<String> args = new ArrayList<>();
        args.add(Long.toString(ttl.toSeconds()));
        for (RankPlayCountDTO row : rows) {
            args.add(row.getPlayCount().toString());
            args.add(row.getSongId().toString());
        }
        args.addAll(List.of(suffix));
        return args.toArray();
    }
}
