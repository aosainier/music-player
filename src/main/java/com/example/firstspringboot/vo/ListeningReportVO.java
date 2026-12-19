package com.example.firstspringboot.vo;

import java.math.BigDecimal;
import java.util.List;

public record ListeningReportVO(long totalPlayCount, long totalDurationSeconds, BigDecimal totalDurationMinutes,
                                List<Artist> topArtists, List<Song> topSongs) {
    public record Totals(Long totalPlayCount, Long totalDurationSeconds) {
    }

    public record Artist(String artist, Long playCount) {
    }

    public record Song(Long songId, String name, String artist, String cover, Long playCount) {
    }
}
