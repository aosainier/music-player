package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 异常歌词人工复核队列项视图。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminLyricReviewVO {

    private Long jobId;

    private Long songId;

    private String songName;

    private String artist;

    private String cover;

    private String previewUrl;

    /**
     * 任务关联的音频版本
     */
    private String audioVersion;

    private String status;

    private int attempts;

    private String referenceText;

    private String lrcContent;

    /**
     * 歌词整体偏移量（秒）
     */
    private Double lyricOffset;

    /**
     * 提交复核时用于检查草稿是否已变更
     */
    private String baseRevision;
}
