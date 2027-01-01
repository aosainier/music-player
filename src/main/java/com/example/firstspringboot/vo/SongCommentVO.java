package com.example.firstspringboot.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 歌曲评论及当前用户的点赞状态
 */
@Data
public class SongCommentVO {

    private Long id;

    private Long userId;

    /**
     * 父评论ID，顶层评论为空
     */
    private Long parentId;

    private String content;

    private LocalDateTime createdAt;

    private String nickname;

    private String avatar;

    private Long likeCount;

    /**
     * 当前用户的点赞标记，0 未点赞，1 已点赞
     */
    private Integer liked;

    private Long replyCount;
}
