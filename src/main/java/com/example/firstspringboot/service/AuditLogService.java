package com.example.firstspringboot.service;

import com.example.firstspringboot.enums.AuditAction;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.vo.AuditLogVO;
import java.util.List;

public interface AuditLogService {

    void record(Long operatorId,
                       String operatorRole,
                       AuditTargetType targetType,
                       Long targetId,
                       AuditAction action,
                       String beforeState,
                       String afterState,
                       String reason);

    String resolveCurrentOperatorRole();

    List<AuditLogVO> listByTarget(AuditTargetType targetType, Long targetId, int limit);
}
