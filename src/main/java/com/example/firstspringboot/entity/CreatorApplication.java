package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 创作者入驻申请实体类
 */
@Data
@TableName("creator_application")
public class CreatorApplication {

    /**
     * 申请ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 申请人ID
     */
    private Long userId;

    /**
     * 艺名
     */
    private String artistName;

    /**
     * 创作者简介
     */
    private String bio;

    /**
     * 作品链接
     */
    private String portfolioUrl;

    /**
     * 审核状态
     */
    private CreatorApplicationStatus status;

    /**
     * 审核人ID
     */
    private Long reviewerId;

    /**
     * 审核备注
     */
    private String reviewRemark;

    /**
     * 申请时间
     */
    private LocalDateTime createdAt;

    /**
     * 更新时间，由数据库维护
     */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;
}
