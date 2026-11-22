package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.CommentLikeDTO;
import com.example.firstspringboot.dto.CommentPublishDTO;
import com.example.firstspringboot.service.SongCommentService;
import com.example.firstspringboot.vo.SongCommentPageVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 歌曲评论接口；身份、限流和数据操作由业务层负责。 */
@RestController
@RequestMapping("/songs/{songId}/comments")
public class SongCommentController {
    @Resource
    private SongCommentService commentService;

    /** 顶层评论及回复共用游标分页接口。 */
    @GetMapping
    public Result<SongCommentPageVO> list(
            @PathVariable("songId") Long songId,
            @RequestParam(value = "before", defaultValue = "0") Long before,
            @RequestParam(value = "parentId", required = false) Long parentId) {
        return Result.success(commentService.list(songId, before, parentId));
    }

    @PostMapping
    public Result<?> publish(@PathVariable("songId") Long songId,
                             @RequestBody CommentPublishDTO dto) {
        commentService.publish(songId, dto);
        return Result.success();
    }

    @PutMapping("/{id}/like")
    public Result<?> like(@PathVariable("songId") Long songId,
                          @PathVariable("id") Long commentId,
                          @RequestBody CommentLikeDTO dto) {
        commentService.setLiked(songId, commentId, Boolean.TRUE.equals(dto.getLiked()));
        return Result.success();
    }

    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable("songId") Long songId,
                            @PathVariable("id") Long commentId) {
        commentService.delete(songId, commentId);
        return Result.success();
    }
}
