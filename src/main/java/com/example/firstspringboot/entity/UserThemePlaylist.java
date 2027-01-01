package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户主题歌单实体类
 */
@Data
@TableName("user_theme_playlist")
public class UserThemePlaylist {

    /**
     * 主题歌单ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 所属用户ID
     */
    private Long userId;

    /**
     * 歌单标题
     */
    private String title;

    /**
     * 生成歌单时使用的搜索词
     */
    private String queryText;

    /**
     * 创建时间
     */
    private LocalDateTime createdAt;
}
