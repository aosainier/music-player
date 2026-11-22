package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.dto.CommentPublishDTO;
import com.example.firstspringboot.entity.SongComment;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.mapper.SongCommentMapper;
import com.example.firstspringboot.mapper.SongCommentLikeMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.SongCommentService;
import com.example.firstspringboot.vo.SongCommentPageVO;
import com.example.firstspringboot.vo.SongCommentVO;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Duration;
import java.util.List;

@Service
public class SongCommentServiceImpl implements SongCommentService {
    private static final int PAGE_SIZE = 20;
    private static final int MAX_CONTENT_LENGTH = 1000;
    private static final String DELETED_CONTENT = "[该评论已删除]";

    @Resource
    private SongCommentMapper commentMapper;
    @Resource
    private SongCommentLikeMapper commentLikeMapper;
    @Resource
    private SongMapper songMapper;
    @Resource
    private RedisTemplate<String, String> redisTemplate;

    @Override
    public SongCommentPageVO list(Long songId, Long before, Long parentId) {
        checkSongExists(songId);
        Long userId = LoginUserContext.getUserId();
        Long viewerId = userId == null ? -1L : userId;
        List<SongCommentVO> comments = commentMapper.selectCommentPage(
                songId, viewerId, parentId, before, PAGE_SIZE + 1);
        boolean hasMore = comments.size() > PAGE_SIZE;
        SongCommentPageVO page = new SongCommentPageVO();
        page.setItems(hasMore ? comments.subList(0, PAGE_SIZE) : comments);
        page.setHasMore(hasMore);
        page.setViewerId(viewerId);
        // 总数仍包含回复，但只统计页面可见的评论。
        page.setTotal(commentMapper.countVisible(songId));
        return page;
    }

    @Override
    @Transactional
    public void publish(Long songId, CommentPublishDTO dto) {
        Long userId = requireLogin();
        checkSongExists(songId);
        String content = dto.getContent() == null ? "" : dto.getContent().trim();
        if (content.isEmpty() || content.length() > MAX_CONTENT_LENGTH) {
            throw new IllegalArgumentException("评论请输入1至1000字");
        }
        if (dto.getParentId() != null) {
            SongComment parent = commentMapper.selectById(dto.getParentId());
            if (parent == null || !songId.equals(parent.getSongId()) || parent.getParentId() != null || DELETED_CONTENT.equals(parent.getContent())) {
                throw new BusinessException("原评论不存在");
            }
        }
        // 评论和回复共用账号级五秒发布间隔。
        Boolean allowed = redisTemplate.opsForValue().setIfAbsent(
                "comment:publish:" + userId, "1", Duration.ofSeconds(5));
        if (!Boolean.TRUE.equals(allowed)) {
            throw new BusinessException("评论太快，请5秒后再试");
        }
        SongComment comment = new SongComment();
        comment.setSongId(songId);
        comment.setUserId(userId);
        comment.setParentId(dto.getParentId());
        comment.setContent(content);
        commentMapper.insert(comment);
    }

    @Override
    public void setLiked(Long songId, Long commentId, boolean liked) {
        Long userId = requireLogin();
        checkCommentExists(songId, commentId);
        // 数据库联合主键保证同一用户不能重复点赞。
        if (liked) {
            commentLikeMapper.insertIfAbsent(commentId, userId);
        } else {
            commentLikeMapper.deleteLike(commentId, userId);
        }
    }

    @Override
    @Transactional
    public void delete(Long songId, Long commentId) {
        Long userId = requireLogin();
        SongComment comment = checkCommentExists(songId, commentId);
        if (!userId.equals(comment.getUserId())) {
            throw new BusinessException("只能删除自己的评论");
        }
        // 保留删除标记供数据追溯，查询层隐藏此评论及其回复。
        commentMapper.update(null, new LambdaUpdateWrapper<SongComment>()
                .eq(SongComment::getId, commentId)
                .eq(SongComment::getSongId, songId)
                .eq(SongComment::getUserId, userId)
                .set(SongComment::getContent, DELETED_CONTENT));
    }

    private void checkSongExists(Long songId) {
        if (songMapper.selectById(songId) == null) {
            throw new BusinessException("歌曲不存在");
        }
    }

    private SongComment checkCommentExists(Long songId, Long commentId) {
        SongComment comment = commentMapper.selectById(commentId);
        if (comment == null || !songId.equals(comment.getSongId()) || DELETED_CONTENT.equals(comment.getContent())) {
            throw new BusinessException("评论不存在");
        }
        if (comment.getParentId() != null) {
            SongComment parent = commentMapper.selectById(comment.getParentId());
            if (parent == null || DELETED_CONTENT.equals(parent.getContent())) {
                throw new BusinessException("评论不存在或已删除");
            }
        }
        return comment;
    }

    private Long requireLogin() {
        return LoginUserContext.requireLoginId("请登录后操作");
    }
}
