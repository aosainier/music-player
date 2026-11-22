package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 歌词返回对象
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricVO {

    /**
     * 歌曲ID
     */
    private Long songId;

    /**
     * LRC 歌词原文，前端 parseLrc 解析
     */
    private String lrc;

    /**
     * 整体时间偏移（秒），effectiveStart = start + offset
     */
    private Double lyricOffset;

    private String status = "unavailable";

    public LyricVO(Long songId, String lrc, Double lyricOffset) {
        this.songId = songId;
        this.lrc = lrc;
        this.lyricOffset = lyricOffset;
    }

    public LyricVO(Long songId, String lrc) {
        this.songId = songId;
        this.lrc = lrc;
        this.lyricOffset = 0.0;
    }
}
