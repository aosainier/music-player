package com.example.firstspringboot.vo;

import lombok.Data;
import java.util.List;

/** 游标分页；total 包含顶层评论和回复。 */
@Data
public class SongCommentPageVO {
    private List<SongCommentVO> items;
    private boolean hasMore;
    private Long total;
    private Long viewerId;
}
