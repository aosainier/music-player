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

    /**
     * {@code ready} 表示已有可展示的 LRC。{@code pending} 和 {@code running} 分别表示
     * 排队和处理中，前端可继续轮询。{@code review} 表示待人工审核，{@code failed}
     * 表示任务失败，{@code unavailable} 表示暂无歌词或可报告的任务状态。
     */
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
