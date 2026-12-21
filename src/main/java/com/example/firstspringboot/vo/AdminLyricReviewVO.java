package com.example.firstspringboot.vo;

/**
 * 异常歌词人工复核队列项视图。
 */
public record AdminLyricReviewVO(
        Long jobId,
        Long songId,
        String songName,
        String artist,
        String cover,
        String previewUrl,
        String audioVersion,
        String status,
        int attempts,
        String referenceText,
        String lrcContent,
        Double lyricOffset
) {
}
