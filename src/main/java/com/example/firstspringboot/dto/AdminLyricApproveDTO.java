package com.example.firstspringboot.dto;

/**
 * 管理员确认或微调歌词并发布请求；两字段均可选，留空时沿用当前待复核草稿与原偏移量。
 */
public record AdminLyricApproveDTO(
        String lrcContent,
        Double lyricOffset,
        Long jobId,
        String baseRevision
) {
    public AdminLyricApproveDTO(String lrcContent, Double lyricOffset) {
        this(lrcContent, lyricOffset, null, null);
    }
}
