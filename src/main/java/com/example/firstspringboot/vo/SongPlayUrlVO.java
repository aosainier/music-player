package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.time.Instant;

/**
 * 歌曲可播放地址签发结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SongPlayUrlVO {

    private Long songId;

    /**
     * 当前可播放的音频地址。
     */
    @ToString.Exclude
    private String url;

    /**
     * 临时地址的绝对过期时间。
     */
    private Instant expiresAt;

    /**
     * 有效期（秒）
     */
    private Integer expiresInSeconds;

    /**
     * 前端据此判断地址是否需要刷新。
     */
    private boolean temporary;
}
