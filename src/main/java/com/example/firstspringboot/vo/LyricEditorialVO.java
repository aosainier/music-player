package com.example.firstspringboot.vo;

import java.time.LocalDateTime;
import java.util.List;

public final class LyricEditorialVO {
    private LyricEditorialVO() {
    }

    public record Editor(Long songId, String songName, String previewUrl, String lrcContent,
                         double lyricOffset, String revision) {
    }

    public record Page<T>(int page, int pageSize, long total, List<T> items) {
    }

    public record Correction(Long id, Long timestampMs, String originalText, String suggestedText,
                             String status, LocalDateTime createdAt, LocalDateTime reviewedAt) {
    }

    public record Version(Long id, String action, String lrcContent, double lyricOffset,
                          LocalDateTime createdAt) {
    }
}
