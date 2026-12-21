package com.example.firstspringboot.vo;

import java.time.Instant;

/**
 * 歌曲可播放地址签发结果。
 */
public record SongPlayUrlVO(
        Long songId,
        String url,
        Instant expiresAt,
        Integer expiresInSeconds,
        boolean temporary
) {
}
