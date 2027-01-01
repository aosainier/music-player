package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MyReportVO {

    private Long id;
    private ContentReportTargetType targetType;
    private Long targetId;
    private String reason;
    private ContentReportStatus status;
    private String handleRemark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String targetSummary;
}
