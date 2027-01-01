package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 歌曲评论实体类
 */
@Data
@TableName("song_comment")
public class SongComment {

    public static final String DELETED_CONTENT = "[该评论已删除]";

    /**
     * 评论ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 歌曲ID
     */
    private Long songId;

    /**
     * 评论用户ID
     */
    private Long userId;

    /**
     * 父评论ID，空表示顶层评论，非空表示对顶层评论的回复
     */
    private Long parentId;

    /**
     * 评论内容
     */
    private String content;

    /**
     * 评论时间（入库时由数据库默认值生成）
     */
    private LocalDateTime createdAt;
}
