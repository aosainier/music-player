package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.CommentPublishDTO;
import com.example.firstspringboot.vo.SongCommentPageVO;

/** 歌曲评论、回复和点赞业务。 */
public interface SongCommentService {

    /**
     * 按评论 ID 倒序分页。返回的 {@code total} 是整首歌可见的评论和回复总数。
     *
     * @param songId 歌曲 ID
     * @param before 上一页最后一条评论的 ID，只返回 ID 更小的记录。空值或非正数从第一页开始
     * @param parentId 父评论 ID。传空值查询顶层评论，传父评论 ID 查询其回复
     * @return 当前页数据、是否还有下一页以及全曲可见评论总数
     */
    SongCommentPageVO list(Long songId, Long before, Long parentId);
    void publish(Long songId, CommentPublishDTO dto);
    void setLiked(Long songId, Long commentId, boolean liked);
    void delete(Long songId, Long commentId);
}
