package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("user_theme_playlist")
public class UserThemePlaylist {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String title;
    private String queryText;
    private LocalDateTime createdAt;
}
