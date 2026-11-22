package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 评论点赞实体类（comment_id + user_id 联合主键，无自增 id，操作由专用 Mapper 方法完成）
 */
@Data
@TableName("song_comment_like")
public class SongCommentLike {

    /**
     * 评论ID（联合主键）
     */
    private Long commentId;

    /**
     * 点赞用户ID（联合主键）
     */
    private Long userId;
}
