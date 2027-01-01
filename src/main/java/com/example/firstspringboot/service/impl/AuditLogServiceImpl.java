package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.firstspringboot.entity.AuditLog;
import com.example.firstspringboot.enums.AuditAction;
import com.example.firstspringboot.enums.AuditTargetType;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.AuditLogMapper;
import com.example.firstspringboot.service.AuditLogService;
import com.example.firstspringboot.vo.AuditLogVO;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 内容审核与风控操作审计日志服务。
 */
@Service("auditLogService")
@NoArgsConstructor
@AllArgsConstructor
public class AuditLogServiceImpl implements AuditLogService {

    private static final int MAX_STATE_LENGTH = 500;
    private static final int MAX_REASON_LENGTH = 1000;
    private static final int MAX_LIMIT = 100;

    @Resource
    private AuditLogMapper auditLogMapper;

    @Override
    public void record(Long operatorId,
                       String operatorRole,
                       AuditTargetType targetType,
                       Long targetId,
                       AuditAction action,
                       String beforeState,
                       String afterState,
                       String reason) {
        if (operatorId == null || targetType == null || targetId == null || action == null) {
            throw new IllegalArgumentException("审计日志必填参数不能为空");
        }
        AuditLog entry = new AuditLog();
        entry.setOperatorId(operatorId);
        entry.setOperatorRole(StringUtils.hasText(operatorRole) ? operatorRole.strip() : resolveCurrentOperatorRole());
        entry.setTargetType(targetType);
        entry.setTargetId(targetId);
        entry.setAction(action.name());
        entry.setBeforeState(truncate(beforeState, MAX_STATE_LENGTH));
        entry.setAfterState(truncate(afterState, MAX_STATE_LENGTH));
        entry.setReason(truncate(reason, MAX_REASON_LENGTH));
        entry.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));

        if (auditLogMapper.insert(entry) != 1) {
            throw new BusinessException("写入审计日志失败");
        }
    }

    @Override
    public String resolveCurrentOperatorRole() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) {
            return "SYSTEM";
        }
        boolean isAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (isAdmin) {
            return "ADMIN";
        }
        boolean isCreator = auth.getAuthorities().stream().anyMatch(a -> "ROLE_CREATOR".equals(a.getAuthority()));
        if (isCreator) {
            return "CREATOR";
        }
        boolean isUser = auth.getAuthorities().stream().anyMatch(a -> "ROLE_USER".equals(a.getAuthority()));
        if (isUser) {
            return "USER";
        }
        return "SYSTEM";
    }

    @Override
    public List<AuditLogVO> listByTarget(AuditTargetType targetType, Long targetId, int limit) {
        if (targetType == null || targetId == null || targetId <= 0) {
            throw new IllegalArgumentException("审计对象参数不合法");
        }
        int safeLimit = Math.min(Math.max(limit, 1), MAX_LIMIT);
        List<AuditLog> rows = auditLogMapper.selectList(new LambdaQueryWrapper<AuditLog>()
                .eq(AuditLog::getTargetType, targetType)
                .eq(AuditLog::getTargetId, targetId)
                .orderByDesc(AuditLog::getCreatedAt, AuditLog::getId)
                .last("LIMIT " + safeLimit));
        return rows.stream().map(AuditLogVO::from).toList();
    }

    private static String truncate(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }
}
