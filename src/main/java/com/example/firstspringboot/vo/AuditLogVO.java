package com.example.firstspringboot.vo;

import com.example.firstspringboot.entity.AuditLog;
import com.example.firstspringboot.enums.AuditTargetType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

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
        AuditLogVO vo = new AuditLogVO();
        vo.setId(log.getId());
        vo.setOperatorId(log.getOperatorId());
        vo.setOperatorRole(log.getOperatorRole());
        vo.setTargetType(log.getTargetType());
        vo.setTargetId(log.getTargetId());
        vo.setAction(log.getAction());
        vo.setBeforeState(log.getBeforeState());
        vo.setAfterState(log.getAfterState());
        vo.setReason(log.getReason());
        vo.setCreatedAt(log.getCreatedAt());
        return vo;
    }
}
