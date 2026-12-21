package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.ContentReport;
import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;

import java.time.LocalDateTime;

/**
 * 普通用户提交举报后的返回视图。
 */
public record ContentReportVO(
        Long id,
        ContentReportTargetType targetType,
        Long targetId,
        String reason,
        ContentReportStatus status,
        LocalDateTime createdAt
) {
    public static ContentReportVO from(ContentReport report) {
        return new ContentReportVO(
                report.getId(),
                report.getTargetType(),
                report.getTargetId(),
                report.getReason(),
                report.getStatus(),
                report.getCreatedAt()
        );
    }
}
