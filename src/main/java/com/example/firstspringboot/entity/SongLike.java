package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 歌曲喜欢实体类（song_id + user_id 联合主键，无自增 id）
 */
@Data
@TableName("song_like")
public class SongLike {

    /**
     * 歌曲ID（联合主键）
     */
    private Long songId;

    /**
     * 喜欢用户ID（联合主键）
     */
    private Long userId;

    /**
     * 创建时间（入库时由数据库默认值生成）
     */
    private LocalDateTime createTime;
}
