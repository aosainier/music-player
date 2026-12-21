package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.firstspringboot.enums.AuditTargetType;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 内容审核与风控操作审计日志实体。
 */
@Data
@TableName("audit_log")
public class AuditLog {

    @TableId(type = IdType.AUTO)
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
}
