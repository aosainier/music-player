package com.example.firstspringboot.mapper;

import com.example.firstspringboot.dto.SongPlayHourDTO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SongPlaySessionMapper {

    Integer currentDuration(
            @Param("userId") Long userId,
            @Param("eventId") String eventId,
            @Param("songId") Long songId);

    List<SongPlayHourDTO> hours(@Param("userId") Long userId, @Param("eventId") String eventId);

    int saveHours(
            @Param("userId") Long userId,
            @Param("eventId") String eventId,
            @Param("songId") Long songId,
            @Param("hours") List<SongPlayHourDTO> hours);

    /** 进度是会话累计值。先判断时长是否增长，再覆盖旧值，重试和乱序上报不改变时间。 */
    int saveProgress(
            @Param("userId") Long userId,
            @Param("eventId") String eventId,
            @Param("songId") Long songId,
            @Param("playDuration") int playDuration,
            @Param("playedAt") LocalDateTime playedAt);
}
