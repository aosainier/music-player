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
        Double lyricOffset,
        String baseRevision
) {
    public AdminLyricReviewVO(Long jobId, Long songId, String songName, String artist, String cover,
                              String previewUrl, String audioVersion, String status, int attempts,
                              String referenceText, String lrcContent, Double lyricOffset) {
        this(jobId, songId, songName, artist, cover, previewUrl, audioVersion, status, attempts,
                referenceText, lrcContent, lyricOffset, null);
    }
}
