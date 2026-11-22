package com.example.firstspringboot.dto;

import lombok.Data;

/** 显式传递目标点赞状态，使重复请求保持幂等。 */
@Data
public class CommentLikeDTO {
    private Boolean liked;
}
