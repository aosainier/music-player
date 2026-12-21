package com.example.firstspringboot.vo;

import java.util.List;

/**
 * 待审核歌曲分页结果。
 */
public record AdminPendingSongPageVO(
        int page,
        int pageSize,
        long total,
        List<AdminPendingSongVO> items
) {
}
