package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("creator_application")
public class CreatorApplication {
    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;
    private String artistName;
    private String bio;
    private String portfolioUrl;
    private CreatorApplicationStatus status;
    private Long reviewerId;
    private String reviewRemark;

    private LocalDateTime createdAt;

    /** 由数据库在记录更新时维护。 */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;
}
