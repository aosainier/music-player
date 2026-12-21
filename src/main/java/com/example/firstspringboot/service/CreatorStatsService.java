package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.DailyPlayStat;
import com.example.firstspringboot.mapper.SongLikeMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongPlayDailyStatsMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.vo.CreatorStatsOverviewVO;
import com.example.firstspringboot.vo.SongDailyTrendPointVO;
import com.example.firstspringboot.vo.SongPlayTrendVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 创作者作品数据分析服务：基于每日播放汇总表 song_play_daily_stats（T+1，Asia/Shanghai）与 song_like。
 */
@Service
public class CreatorStatsService {

    private final SongMapper songMapper;
    private final SongPlayDailyStatsMapper dailyStatsMapper;
    private final SongLikeMapper songLikeMapper;
    private final Clock clock;

    @Autowired
    public CreatorStatsService(SongMapper songMapper,
                               SongPlayDailyStatsMapper dailyStatsMapper,
                               SongLikeMapper songLikeMapper) {
        this(songMapper, dailyStatsMapper, songLikeMapper, Clock.system(SongPlayRecorded.ZONE));
    }

    CreatorStatsService(SongMapper songMapper,
                        SongPlayDailyStatsMapper dailyStatsMapper,
                        SongLikeMapper songLikeMapper,
                        Clock clock) {
        this.songMapper = songMapper;
        this.dailyStatsMapper = dailyStatsMapper;
        this.songLikeMapper = songLikeMapper;
        this.clock = clock;
    }

    public CreatorStatsOverviewVO overview() {
        Long creatorId = LoginUserContext.requireLoginId("请先登录");
        long songCount = songMapper.selectCount(new LambdaQueryWrapper<Song>()
                .eq(Song::getCreatorId, creatorId));
        if (songCount <= 0) {
            return new CreatorStatsOverviewVO(0L, 0L, 0L, 0L);
        }

        LocalDate yesterday = LocalDate.now(clock).minusDays(1);
        long totalPlayCount = dailyStatsMapper.sumEffectivePlaysByCreator(creatorId);
        long totalLikeCount = songLikeMapper.countByCreatorId(creatorId);
        long yesterdayPlayCount = dailyStatsMapper.sumEffectivePlaysByCreatorOnDate(creatorId, yesterday);
        return new CreatorStatsOverviewVO(songCount, totalPlayCount, totalLikeCount, yesterdayPlayCount);
    }

    public SongPlayTrendVO songTrend(Long songId, int days) {
        Long creatorId = LoginUserContext.requireLoginId("请先登录");
        if (songId == null || songId <= 0) {
            throw new IllegalArgumentException("歌曲ID必须大于0");
        }
        if (days != 7 && days != 30) {
            throw new IllegalArgumentException("统计天数仅支持 7 或 30");
        }

        Song song = songMapper.selectById(songId);
        if (song == null) {
            throw new BusinessException("歌曲不存在");
        }
        if (!creatorId.equals(song.getCreatorId())) {
            throw new AccessDeniedException("无权查看他人的作品数据");
        }

        LocalDate endDate = LocalDate.now(clock).minusDays(1);
        LocalDate startDate = endDate.minusDays(days - 1L);
        List<DailyPlayStat> rows = dailyStatsMapper.selectDailyTrendBySong(songId, startDate, endDate);

        Map<LocalDate, Long> playsByDate = new HashMap<>();
        if (rows != null) {
            for (DailyPlayStat row : rows) {
                if (row != null && row.statDate() != null) {
                    long count = row.playCount() == null ? 0L : row.playCount();
                    playsByDate.put(row.statDate(), count);
                }
            }
        }

        List<SongDailyTrendPointVO> trend = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            LocalDate date = startDate.plusDays(i);
            trend.add(new SongDailyTrendPointVO(date, playsByDate.getOrDefault(date, 0L)));
        }

        long likeCount = songLikeMapper.countBySongId(songId);
        return new SongPlayTrendVO(song.getId(), song.getName(), days, likeCount, List.copyOf(trend));
    }
}
