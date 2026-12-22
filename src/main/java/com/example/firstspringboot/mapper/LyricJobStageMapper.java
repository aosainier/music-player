package com.example.firstspringboot.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface LyricJobStageMapper {
    @Insert("""
            INSERT INTO lyric_job_stage (job_id, attempt, stage)
            SELECT id, attempts, #{stage} FROM song_lyric_job
            WHERE id = #{id} AND status = 'running' AND execution_token = #{token} AND lease_until > #{now}
            FOR UPDATE
            """)
    int recordRunningStage(@Param("id") long id, @Param("token") String token,
                           @Param("now") long now, @Param("stage") String stage);

    @Select("""
            SELECT id, attempt, stage, failure_reason AS failureReason, created_at AS createdAt
            FROM lyric_job_stage WHERE job_id = #{jobId}
            ORDER BY id DESC LIMIT 200
            """)
    List<StageEntry> latestStages(@Param("jobId") long jobId);

    @Select("""
            SELECT failure_reason AS reason, COUNT(*) AS count
            FROM lyric_job_stage
            WHERE created_at >= TIMESTAMPADD(HOUR, -#{hours}, CURRENT_TIMESTAMP(3))
              AND stage IN ('QUEUED', 'FAILED') AND failure_reason IS NOT NULL
            GROUP BY failure_reason ORDER BY count DESC, reason
            """)
    List<FailureCount> countFailures(@Param("hours") int hours);

    record StageEntry(long id, int attempt, String stage, String failureReason, LocalDateTime createdAt) {}
    record FailureCount(String reason, long count) {}
}
