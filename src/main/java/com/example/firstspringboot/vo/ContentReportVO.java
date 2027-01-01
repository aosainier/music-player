package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.ContentReport;
import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 普通用户提交举报后的返回视图。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ContentReportVO {

    private Long id;

    private ContentReportTargetType targetType;

    private Long targetId;

    private String reason;

    private ContentReportStatus status;

    private LocalDateTime createdAt;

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
