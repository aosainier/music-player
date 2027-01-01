package com.example.firstspringboot.vo;

import java.math.BigDecimal;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ListeningReportVO {

    private long totalPlayCount;
    private long totalDurationSeconds;
    private BigDecimal totalDurationMinutes;
    private List<Artist> topArtists;
    private List<Song> topSongs;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Totals {

        private Long totalPlayCount;
        private Long totalDurationSeconds;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Artist {

        private String artist;
        private Long playCount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Song {

        private Long songId;
        private String name;
        private String artist;
        private String cover;
        private Long playCount;
    }
}
