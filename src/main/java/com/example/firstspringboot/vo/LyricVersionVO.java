package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 歌词历史版本，包含该版本的歌词和时间偏移
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricVersionVO {

    private Long id;

    private String action;

    private String lrcContent;

    /**
     * 歌词整体偏移量（秒）
     */
    private double lyricOffset;

    private LocalDateTime createdAt;
}
