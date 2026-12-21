package com.example.firstspringboot.mapper;

import com.example.firstspringboot.entity.SongLyricJob;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface SongLyricJobMapper {

    @Insert("""
            INSERT INTO song_lyric_job (song_id, audio_version) VALUES (#{songId}, #{version})
            ON DUPLICATE KEY UPDATE id = id
            """)
    void enqueue(@Param("songId") Long songId, @Param("version") String version);

    @Select("""
            SELECT id, song_id, audio_version, status, attempts, reference_text, failure_reason,
                   CASE WHEN status = 'ready' THEN lrc_content END AS lrc_content
            FROM song_lyric_job WHERE song_id = #{songId} AND audio_version = #{version}
            """)
    SongLyricJob find(@Param("songId") Long songId, @Param("version") String version);

    @Update("""
            UPDATE song_lyric_job
            SET status = 'pending', attempts = 0, available_at = 0, reference_text = #{reference}
            WHERE id = #{id} AND status IN ('ready', 'review') AND NOT (failure_reason <=> 'MANUAL_REVIEW')
              AND NOT (BINARY reference_text <=> BINARY #{reference})
            """)
    void requeueForReference(@Param("id") Long id, @Param("reference") String reference);

    @Update("""
            UPDATE song_lyric_job
            SET status = 'pending', attempts = 0, available_at = 0, lease_until = 0, execution_token = NULL,
                failure_reason = NULL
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
            UPDATE song_lyric_job SET status = 'failed', execution_token = NULL, available_at = #{retryAfter},
                failure_reason = 'LEASE_EXPIRED'
            WHERE id = #{id} AND status = 'running' AND lease_until <= #{now} AND attempts >= #{max}
            """)
    void expire(@Param("id") Long id, @Param("now") long now, @Param("max") int max,
                @Param("retryAfter") long retryAfter);

    /**
     * 仅允许持有当前执行令牌且租约仍有效的 worker 写回结果。
     * 返回 0 表示本次执行已失去写回资格，例如任务已被重新领取。
     */
    @Update("""
            UPDATE song_lyric_job
            SET status = #{status}, execution_token = NULL, available_at = #{available},
                lrc_content = COALESCE(NULLIF(#{lrc}, ''), lrc_content),
                reference_text = COALESCE(#{reference}, reference_text),
                failure_reason = #{failureReason}
            WHERE id = #{id} AND status = 'running' AND execution_token = #{token} AND lease_until > #{now}
            """)
    int finish(@Param("id") Long id, @Param("token") String token, @Param("now") long now,
               @Param("status") String status, @Param("available") long available,
               @Param("lrc") String lrc, @Param("reference") String reference,
               @Param("failureReason") String failureReason);

    @Select("""
            <script>
            SELECT j.id, j.song_id, j.audio_version, j.status, j.attempts
            FROM song_lyric_job j
            INNER JOIN (
                SELECT song_id, MAX(id) AS max_id
                FROM song_lyric_job
                WHERE song_id IN
                <foreach collection="songIds" item="id" open="(" separator="," close=")">
                    #{id}
                </foreach>
                GROUP BY song_id
            ) latest ON j.id = latest.max_id
            </script>
            """)
    List<SongLyricJob> findLatestBySongIds(@Param("songIds") List<Long> songIds);

    @Select("""
            SELECT COUNT(*)
            FROM song_lyric_job j
            INNER JOIN (
                SELECT song_id, MAX(id) AS max_id
                FROM song_lyric_job
                GROUP BY song_id
            ) latest ON j.id = latest.max_id
            INNER JOIN song s ON s.id = j.song_id
            WHERE j.status = 'review'
            """)
    long countLatestReviewJobs();

    @Select("""
            SELECT j.id, j.song_id, j.audio_version, j.status, j.attempts, j.reference_text, j.lrc_content
            FROM song_lyric_job j
            INNER JOIN (
                SELECT song_id, MAX(id) AS max_id
                FROM song_lyric_job
                GROUP BY song_id
            ) latest ON j.id = latest.max_id
            INNER JOIN song s ON s.id = j.song_id
            WHERE j.status = 'review'
            ORDER BY j.id ASC
            LIMIT #{offset}, #{limit}
            """)
    List<SongLyricJob> findLatestReviewJobs(@Param("offset") long offset, @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*) FROM song_lyric_job j
            WHERE j.status = 'failed'
              AND NOT EXISTS (SELECT 1 FROM song_lyric_job newer WHERE newer.song_id = j.song_id AND newer.id > j.id)
            """)
    long countLatestFailedJobs();

    @Select("""
            SELECT j.id, j.song_id, j.audio_version, j.status, j.attempts, j.failure_reason
            FROM song_lyric_job j
            WHERE j.status = 'failed'
              AND NOT EXISTS (SELECT 1 FROM song_lyric_job newer WHERE newer.song_id = j.song_id AND newer.id > j.id)
            ORDER BY j.id DESC LIMIT #{offset}, #{limit}
            """)
    List<SongLyricJob> findLatestFailedJobs(@Param("offset") long offset, @Param("limit") int limit);

    @Select("SELECT id, song_id, audio_version, status, attempts, failure_reason FROM song_lyric_job WHERE id = #{id}")
    SongLyricJob findById(@Param("id") Long id);

    @Update("""
            UPDATE song_lyric_job j
            LEFT JOIN song_lyric_job newer ON newer.song_id = j.song_id AND newer.id > j.id
            SET j.status = 'pending', j.attempts = 0, j.available_at = 0, j.lease_until = 0,
                j.execution_token = NULL, j.failure_reason = NULL, j.lrc_content = NULL
            WHERE j.id = #{id} AND j.status = 'failed' AND newer.id IS NULL
            """)
    int retryLatestFailedJob(@Param("id") Long id);

    @Update("""
            UPDATE song_lyric_job j
            LEFT JOIN song_lyric_job newer ON newer.song_id = j.song_id AND newer.id > j.id
            SET j.status = 'review', j.available_at = 0, j.lease_until = 0,
                j.execution_token = NULL, j.failure_reason = 'MANUAL_REVIEW'
            WHERE j.id = #{id} AND j.status = 'failed' AND newer.id IS NULL
            """)
    int transferLatestFailedJob(@Param("id") Long id);

    @Select("""
            SELECT id, song_id, audio_version, status, attempts, reference_text, lrc_content, failure_reason
            FROM song_lyric_job
            WHERE song_id = #{songId}
            ORDER BY id DESC
            LIMIT 1
            """)
    SongLyricJob findLatestBySongId(@Param("songId") Long songId);

    @Update("""
            UPDATE song_lyric_job
            SET status = 'ready',
                execution_token = NULL,
                available_at = 0,
                lease_until = 0,
                lrc_content = #{lrc},
                reference_text = #{reference},
                failure_reason = NULL
            WHERE id = #{id} AND status = 'review'
            """)
    int approveReviewJob(@Param("id") Long id, @Param("lrc") String lrc, @Param("reference") String reference);
}
