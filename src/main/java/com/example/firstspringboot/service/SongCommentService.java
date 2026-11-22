package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.CommentPublishDTO;
import com.example.firstspringboot.vo.SongCommentPageVO;

/** 歌曲评论、回复和点赞业务。 */
public interface SongCommentService {
    SongCommentPageVO list(Long songId, Long before, Long parentId);
    void publish(Long songId, CommentPublishDTO dto);
    void setLiked(Long songId, Long commentId, boolean liked);
    void delete(Long songId, Long commentId);
}
