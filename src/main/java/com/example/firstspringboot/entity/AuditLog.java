package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.firstspringboot.enums.AuditTargetType;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 内容审核与风控操作审计日志实体类
 */
@Data
@TableName("audit_log")
public class AuditLog {

    /**
     * 日志ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 操作人ID
     */
    private Long operatorId;

    /**
     * 操作时的用户角色
     */
    private String operatorRole;

    /**
     * 操作对象类型
     */
    private AuditTargetType targetType;

    /**
     * 操作对象ID
     */
    private Long targetId;

    /**
     * 操作类型
     */
    private String action;

    /**
     * 操作前的状态快照
     */
    private String beforeState;

    /**
     * 操作后的状态快照
     */
    private String afterState;

    /**
     * 操作原因
     */
    private String reason;

    /**
     * 操作时间
     */
    private LocalDateTime createdAt;
}
