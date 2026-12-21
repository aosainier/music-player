package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;

import java.time.LocalDateTime;
import java.util.List;

public record MyReportPageVO(int page, int pageSize, long total, List<Item> items) {
    public record Item(Long id, ContentReportTargetType targetType, Long targetId, String reason,
                       ContentReportStatus status, String handleRemark, LocalDateTime createdAt,
                       LocalDateTime updatedAt, String targetSummary) {
    }
}
