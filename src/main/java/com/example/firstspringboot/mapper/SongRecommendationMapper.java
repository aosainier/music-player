package com.example.firstspringboot.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SongRecommendationMapper {
    @Select("""
            SELECT recent.song_id AS songId, COUNT(*) AS plays,
                   TIMESTAMPDIFF(DAY, MAX(recent.created_at), CURRENT_TIMESTAMP) AS daysAgo
            FROM (
                SELECT song_id, created_at
                FROM song_play_event
                WHERE user_id = #{userId}
                  AND created_at BETWEEN DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 30 DAY) AND CURRENT_TIMESTAMP
                  AND play_duration > 0
                ORDER BY created_at DESC, id DESC
                LIMIT 200
            ) recent
            GROUP BY recent.song_id
            """)
    List<RecentPlay> recentPlays(long userId);

    @Select("""
            SELECT song_id
            FROM song_like
            WHERE user_id = #{userId}
            ORDER BY create_time DESC, song_id DESC
            LIMIT 50
            """)
    List<Long> recentLikes(long userId);

    record RecentPlay(long songId, int plays, int daysAgo) {
    }
}
