package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员端举报记录详情视图。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminReportVO {

    private Long id;
    private Long reporterId;
    private String reporterUsername;
    private String reporterNickname;
    private ContentReportTargetType targetType;
    private Long targetId;
    private String targetSummary;
    private SongPublishStatus targetSongPublishStatus;
    private SongModerationStatus targetSongModerationStatus;
    private String reason;
    private ContentReportStatus status;
    private Long handlerId;
    private String handlerUsername;
    private String handlerNickname;
    private String handleRemark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String evidence;
}
