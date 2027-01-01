package com.example.firstspringboot.vo;

import lombok.Data;

import java.util.List;

/**
 * 评论游标分页，total 包含顶层评论和回复
 */
@Data
public class SongCommentPageVO {

    private List<SongCommentVO> items;

    private boolean hasMore;

    private Long total;

    /**
     * 当前查看评论的用户ID
     */
    private Long viewerId;
}
