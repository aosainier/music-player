package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.dto.RecentPlayDTO;
import com.example.firstspringboot.entity.SongPlayEvent;
import com.example.firstspringboot.vo.ListeningReportVO;
import com.example.firstspringboot.vo.PlayHistoryItemVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SongPlayEventMapper extends BaseMapper<SongPlayEvent> {

    long countHistory(@Param("userId") Long userId, @Param("deduplicate") boolean deduplicate);

    List<PlayHistoryItemVO> selectHistory(
            @Param("userId") Long userId,
            @Param("offset") long offset,
            @Param("limit") int limit,
            @Param("deduplicate") boolean deduplicate);

    ListeningReportVO.Totals selectListeningTotals(@Param("userId") Long userId);

    List<ListeningReportVO.Artist> selectTopArtists(@Param("userId") Long userId);

    List<ListeningReportVO.Song> selectTopSongs(@Param("userId") Long userId);

    List<RecentPlayDTO> selectRecentPlays(@Param("userId") long userId);
}
