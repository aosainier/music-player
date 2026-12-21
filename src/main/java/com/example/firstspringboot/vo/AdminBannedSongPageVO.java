package com.example.firstspringboot.vo;

import java.util.List;

/**
 * 管理员端违规封禁歌曲分页响应。
 */
public record AdminBannedSongPageVO(
        int page,
        int pageSize,
        long total,
        List<AdminBannedSongVO> items
) {
}
