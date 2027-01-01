package com.example.firstspringboot.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员确认或微调歌词并发布请求；两字段均可选，留空时沿用当前待复核草稿与原偏移量。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminLyricApproveDTO {

    private String lrcContent;

    private Double lyricOffset;

    private Long jobId;

    private String baseRevision;
    public AdminLyricApproveDTO(String lrcContent, Double lyricOffset) {
        this(lrcContent, lyricOffset, null, null);
    }
}
