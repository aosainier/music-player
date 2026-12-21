package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

import java.time.LocalDateTime;

/**
 * 管理员端举报记录详情视图。
 */
public record AdminReportVO(
        Long id,
        Long reporterId,
        String reporterUsername,
        String reporterNickname,
        ContentReportTargetType targetType,
        Long targetId,
        String targetSummary,
        SongPublishStatus targetSongPublishStatus,
        SongModerationStatus targetSongModerationStatus,
        String reason,
        ContentReportStatus status,
        Long handlerId,
        String handlerUsername,
        String handlerNickname,
        String handleRemark,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String evidence
) {
}
