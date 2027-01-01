package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 用户主题歌单与歌曲关联实体类
 */
@Data
@TableName("user_theme_playlist_song")
public class UserThemePlaylistSong {

    /**
     * 关联ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 主题歌单ID
     */
    private Long playlistId;

    /**
     * 歌曲ID
     */
    private Long songId;

    /**
     * 歌曲在歌单中的排序
     */
    private Integer sort;
}
