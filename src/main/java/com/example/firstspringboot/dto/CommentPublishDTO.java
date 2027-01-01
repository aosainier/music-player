package com.example.firstspringboot.dto;

import lombok.Data;

/** 发布评论或一层回复的请求参数。 */
@Data
public class CommentPublishDTO {
    private String content;

    private Long parentId;
}
