package com.example.firstspringboot.vo;

import java.util.List;

/**
 * 异常歌词人工复核队列分页结果。
 */
public record AdminLyricReviewPageVO(
        int page,
        int pageSize,
        long total,
        List<AdminLyricReviewVO> items
) {
}
