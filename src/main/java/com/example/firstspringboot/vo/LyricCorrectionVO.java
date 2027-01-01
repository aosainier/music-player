package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 歌词纠错建议及审核进度
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LyricCorrectionVO {

    private Long id;

    /**
     * 纠错位置对应的播放时间（毫秒）
     */
    private Long timestampMs;

    private String originalText;

    private String suggestedText;

    private String status;

    private LocalDateTime createdAt;

    private LocalDateTime reviewedAt;
}
