package com.example.firstspringboot.vo;

import java.util.List;

/**
 * 创作者作品分页结果。
 */
public record CreatorSongPageVO(
        int page,
        int pageSize,
        long total,
        List<CreatorSongVO> items
) {
}
