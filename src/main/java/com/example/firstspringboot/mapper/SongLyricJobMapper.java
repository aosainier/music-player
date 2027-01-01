package com.example.firstspringboot.mapper;

import com.example.firstspringboot.entity.SongLyricJob;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SongLyricJobMapper {

    void enqueue(@Param("songId") Long songId, @Param("version") String version);

    SongLyricJob find(@Param("songId") Long songId, @Param("version") String version);

    void requeueForReference(@Param("id") Long id, @Param("reference") String reference);

    int requeueFailed(@Param("id") Long id, @Param("now") long now);

    SongLyricJob next(@Param("now") long now);

    int claim(
            @Param("id") Long id,
            @Param("token") String token,
            @Param("now") long now,
            @Param("lease") long lease,
            @Param("previousAttempts") int previousAttempts,
            @Param("max") int max);

    void expire(
            @Param("id") Long id,
            @Param("now") long now,
            @Param("max") int max,
            @Param("retryAfter") long retryAfter);

    /**
     * 仅允许持有当前执行令牌且租约仍有效的 worker 写回结果。
     * 返回 0 表示本次执行已失去写回资格，例如任务已被重新领取。
     */
    int finish(
            @Param("id") Long id,
            @Param("token") String token,
            @Param("now") long now,
            @Param("status") String status,
            @Param("available") long available,
            @Param("lrc") String lrc,
            @Param("reference") String reference,
            @Param("failureReason") String failureReason);

    List<SongLyricJob> findLatestBySongIds(@Param("songIds") List<Long> songIds);

    long countLatestReviewJobs();

    List<SongLyricJob> findLatestReviewJobs(@Param("offset") long offset, @Param("limit") int limit);

    long countLatestFailedJobs();

    List<SongLyricJob> findLatestFailedJobs(@Param("offset") long offset, @Param("limit") int limit);

    SongLyricJob findById(@Param("id") Long id);

    int retryLatestFailedJob(@Param("id") Long id);

    int transferLatestFailedJob(@Param("id") Long id);

    SongLyricJob findLatestBySongId(@Param("songId") Long songId);

    int approveReviewJob(
            @Param("id") Long id,
            @Param("lrc") String lrc,
            @Param("reference") String reference);
}
