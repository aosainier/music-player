package com.example.firstspringboot.mapper;

import com.example.firstspringboot.entity.SongLyricJob;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface SongLyricJobMapper {

    @Insert("""
            INSERT INTO song_lyric_job (song_id, audio_version) VALUES (#{songId}, #{version})
            ON DUPLICATE KEY UPDATE id = id
            """)
    void enqueue(@Param("songId") Long songId, @Param("version") String version);

    @Select("""
            SELECT id, song_id, audio_version, status, attempts, reference_text,
                   CASE WHEN status = 'ready' THEN lrc_content END AS lrc_content
            FROM song_lyric_job WHERE song_id = #{songId} AND audio_version = #{version}
            """)
    SongLyricJob find(@Param("songId") Long songId, @Param("version") String version);

    @Update("""
            UPDATE song_lyric_job
            SET status = 'pending', attempts = 0, available_at = 0, reference_text = #{reference}
            WHERE id = #{id} AND status IN ('ready', 'review')
              AND NOT (BINARY reference_text <=> BINARY #{reference})
            """)
    void requeueForReference(@Param("id") Long id, @Param("reference") String reference);

    @Update("""
            UPDATE song_lyric_job
            SET status = 'pending', attempts = 0, available_at = 0, lease_until = 0, execution_token = NULL
            WHERE id = #{id} AND status = 'failed' AND available_at <= #{now}
            """)
    int requeueFailed(@Param("id") Long id, @Param("now") long now);

    @Select("""
            SELECT id, song_id, audio_version, status, attempts
            FROM song_lyric_job
            WHERE (status = 'pending' AND available_at <= #{now})
               OR (status = 'running' AND lease_until <= #{now})
            ORDER BY id LIMIT 1
            """)
    SongLyricJob next(@Param("now") long now);

    @Update("""
            UPDATE song_lyric_job
            SET status = 'running', attempts = attempts + 1, execution_token = #{token}, lease_until = #{lease}
            WHERE id = #{id} AND attempts = #{previousAttempts} AND attempts < #{max}
              AND ((status = 'pending' AND available_at <= #{now})
                OR (status = 'running' AND lease_until <= #{now}))
            """)
    int claim(@Param("id") Long id, @Param("token") String token, @Param("now") long now,
              @Param("lease") long lease, @Param("previousAttempts") int previousAttempts, @Param("max") int max);

    @Update("""
            UPDATE song_lyric_job SET status = 'failed', execution_token = NULL, available_at = #{retryAfter}
            WHERE id = #{id} AND status = 'running' AND lease_until <= #{now} AND attempts >= #{max}
            """)
    void expire(@Param("id") Long id, @Param("now") long now, @Param("max") int max,
                @Param("retryAfter") long retryAfter);

    @Update("""
            UPDATE song_lyric_job
            SET status = #{status}, execution_token = NULL, available_at = #{available},
                lrc_content = COALESCE(NULLIF(#{lrc}, ''), lrc_content),
                reference_text = COALESCE(#{reference}, reference_text)
            WHERE id = #{id} AND status = 'running' AND execution_token = #{token} AND lease_until > #{now}
            """)
    int finish(@Param("id") Long id, @Param("token") String token, @Param("now") long now,
               @Param("status") String status, @Param("available") long available,
               @Param("lrc") String lrc, @Param("reference") String reference);
}
