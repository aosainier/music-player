package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 当前用户提交的举报及处理进度
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MyReportVO {

    private Long id;

    private ContentReportTargetType targetType;

    private Long targetId;

    private String reason;

    private ContentReportStatus status;

    /**
     * 举报处理备注
     */
    private String handleRemark;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private String targetSummary;
}
