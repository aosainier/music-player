package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.firstspringboot.enums.ContentReportStatus;
import com.example.firstspringboot.enums.ContentReportTargetType;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 内容举报实体类
 */
@Data
@TableName("content_report")
public class ContentReport {

    /**
     * 举报ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 举报人ID
     */
    private Long reporterId;

    /**
     * 被举报对象类型
     */
    private ContentReportTargetType targetType;

    /**
     * 被举报对象ID
     */
    private Long targetId;

    /**
     * 举报原因
     */
    private String reason;

    /**
     * 提交举报时保存的内容证据
     */
    private String targetEvidence;

    /**
     * 处理状态
     */
    private ContentReportStatus status;

    /**
     * 处理人ID
     */
    private Long handlerId;

    /**
     * 处理备注
     */
    private String handleRemark;

    /**
     * 举报时间
     */
    private LocalDateTime createdAt;

    /**
     * 更新时间，由数据库维护
     */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;
}
