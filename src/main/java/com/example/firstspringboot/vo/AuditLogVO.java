package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.AuditLog;
import com.example.firstspringboot.enums.AuditTargetType;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 审计日志视图。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogVO {

    private Long id;
    private Long operatorId;
    private String operatorRole;
    private AuditTargetType targetType;
    private Long targetId;
    private String action;
    private String beforeState;
    private String afterState;
    private String reason;
    private LocalDateTime createdAt;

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
