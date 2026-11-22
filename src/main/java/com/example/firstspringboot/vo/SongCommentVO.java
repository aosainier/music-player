package com.example.firstspringboot.vo;

import lombok.Data;
import java.time.LocalDateTime;

/** 评论列表展示数据，保留现有前端字段约定。 */
@Data
public class SongCommentVO {
    private Long id;
    private Long userId;
    private Long parentId;
    private String content;
    private LocalDateTime createdAt;
    private String nickname;
    private String avatar;
    private Long likeCount;
    private Integer liked;
    private Long replyCount;
}
