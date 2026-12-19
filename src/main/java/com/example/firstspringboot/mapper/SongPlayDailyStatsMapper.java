package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.SongPlayDailyStats;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface SongPlayDailyStatsMapper extends BaseMapper<SongPlayDailyStats> {
    /** 按存储日期汇总有效播放，起始日期包含，结束日期不包含。 */
    int summarize(@Param("start") LocalDate start, @Param("end") LocalDate end);

    /** 汇总指定日期范围内每首歌的播放次数，起始日期包含，结束日期不包含。 */
    List<RankPlayCount> sumPeriod(@Param("start") LocalDate start, @Param("end") LocalDate end);
}
