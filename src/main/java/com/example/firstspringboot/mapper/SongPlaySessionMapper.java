package com.example.firstspringboot.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface SongPlaySessionMapper {
    record Hour(LocalDateTime start, Integer seconds, LocalDateTime lastPlayedAt) {}

    @Select("""
            SELECT play_duration FROM song_play_session
            WHERE user_id = #{userId} AND event_id = #{eventId} AND song_id = #{songId}
            FOR UPDATE
            """)
    Integer currentDuration(@Param("userId") Long userId, @Param("eventId") String eventId,
                            @Param("songId") Long songId);

    @Select("""
            SELECT hour_start AS start, play_duration AS seconds, last_played_at AS lastPlayedAt
            FROM song_play_hour WHERE user_id = #{userId} AND event_id = #{eventId} FOR UPDATE
            """)
    List<Hour> hours(@Param("userId") Long userId, @Param("eventId") String eventId);

    @Insert("""
            <script>
            INSERT INTO song_play_hour (user_id, event_id, song_id, hour_start, play_duration, last_played_at)
            VALUES
            <foreach collection="hours" item="hour" separator=",">
              (#{userId}, #{eventId}, #{songId}, #{hour.start}, #{hour.seconds}, #{hour.lastPlayedAt})
            </foreach>
            ON DUPLICATE KEY UPDATE
                last_played_at = IF(VALUES(play_duration) > play_duration, VALUES(last_played_at), last_played_at),
                play_duration = GREATEST(play_duration, VALUES(play_duration))
            </script>
            """)
    int saveHours(@Param("userId") Long userId, @Param("eventId") String eventId,
                  @Param("songId") Long songId, @Param("hours") List<Hour> hours);

    /** 进度是会话累计值。先判断时长是否增长，再覆盖旧值，重试和乱序上报不改变时间。 */
    @Insert("""
            INSERT INTO song_play_session (user_id, event_id, song_id, play_duration, created_at, updated_at)
            VALUES (#{userId}, #{eventId}, #{songId}, #{playDuration}, #{playedAt}, #{playedAt})
            ON DUPLICATE KEY UPDATE
                updated_at = IF(song_id = #{songId} AND play_duration < #{playDuration},
                                GREATEST(updated_at, #{playedAt}), updated_at),
                play_duration = IF(song_id = #{songId}, GREATEST(play_duration, #{playDuration}), play_duration)
            """)
    int saveProgress(@Param("userId") Long userId,
                     @Param("eventId") String eventId,
                     @Param("songId") Long songId,
                     @Param("playDuration") int playDuration,
                     @Param("playedAt") LocalDateTime playedAt);
}
