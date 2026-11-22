package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 歌单实体类（系统歌单，全局一份）
 */
@Data
@TableName("playlist")
public class Playlist {

    /**
     * 歌单ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 歌单名
     */
    private String name;

    /**
     * 封面地址
     */
    private String cover;

    /**
     * 简介
     */
    private String description;

    /**
     * 展示顺序，小在前
     */
    private Integer sort;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
