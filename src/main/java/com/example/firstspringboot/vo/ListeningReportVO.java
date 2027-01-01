package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * 用户听歌汇总及常听歌手、歌曲排行
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ListeningReportVO {

    private long totalPlayCount;

    /**
     * 累计听歌时长（秒）
     */
    private long totalDurationSeconds;

    /**
     * 累计听歌时长（分钟）
     */
    private BigDecimal totalDurationMinutes;

    private List<Artist> topArtists;

    private List<Song> topSongs;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Totals {

        private Long totalPlayCount;

        /**
         * 累计听歌时长（秒）
         */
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
