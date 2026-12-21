package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.AuditLog;
import com.example.firstspringboot.enums.AuditTargetType;

import java.time.LocalDateTime;

/**
 * 审计日志视图。
 */
public record AuditLogVO(
        Long id,
        Long operatorId,
        String operatorRole,
        AuditTargetType targetType,
        Long targetId,
        String action,
        String beforeState,
        String afterState,
        String reason,
        LocalDateTime createdAt
) {
    public static AuditLogVO from(AuditLog log) {
        return new AuditLogVO(
                log.getId(),
                log.getOperatorId(),
                log.getOperatorRole(),
                log.getTargetType(),
                log.getTargetId(),
                log.getAction(),
                log.getBeforeState(),
                log.getAfterState(),
                log.getReason(),
                log.getCreatedAt()
        );
    }
}
