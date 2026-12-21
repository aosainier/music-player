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

@Data
@TableName("content_report")
public class ContentReport {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long reporterId;
    private ContentReportTargetType targetType;
    private Long targetId;
    private String reason;
    private String targetEvidence;
    private ContentReportStatus status;
    private Long handlerId;
    private String handleRemark;

    private LocalDateTime createdAt;

    /** 由数据库在记录更新时维护。 */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;
}
