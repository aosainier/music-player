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
    private String audioVersion;
    private String status;
    private int attempts;
    private String referenceText;
    private String lrcContent;
    private Double lyricOffset;
    private String baseRevision;

    public AdminLyricReviewVO(Long jobId, Long songId, String songName, String artist, String cover,
                              String previewUrl, String audioVersion, String status, int attempts,
                              String referenceText, String lrcContent, Double lyricOffset) {
        this(jobId, songId, songName, artist, cover, previewUrl, audioVersion, status, attempts,
                referenceText, lrcContent, lyricOffset, null);
    }
}
