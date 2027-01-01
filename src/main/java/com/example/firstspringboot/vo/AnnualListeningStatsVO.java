package com.example.firstspringboot.vo;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 年度听歌统计，快照读取时通过构造参数校验字段完整性
 */
@Data
@NoArgsConstructor
public class AnnualListeningStatsVO {

    private int year;

    private int listeningDays;

    /**
     * 累计听歌时长（秒）
     */
    private long totalDurationSeconds;

    private long totalPlayCount;

    private long repeatPlayCount;

    private int songCount;

    private Artist favoriteArtist;

    private List<Track> topSongs;

    private Map<LocalDate, Totals> daily;

    private Map<Integer, Totals> monthly;

    private Map<String, Totals> seasonal;

    private Map<String, Totals> timePeriods;

    private Map<String, Totals> genres;

    private Coverage coverage;

    private NightPlay latestNightPlay;

    @JsonCreator
    public AnnualListeningStatsVO(
            @JsonProperty("year") int year,
            @JsonProperty("listeningDays") int listeningDays,
            @JsonProperty("totalDurationSeconds") long totalDurationSeconds,
            @JsonProperty("totalPlayCount") long totalPlayCount,
            @JsonProperty("repeatPlayCount") long repeatPlayCount,
            @JsonProperty("songCount") int songCount,
            @JsonProperty("favoriteArtist") Artist favoriteArtist,
            @JsonProperty("topSongs") List<Track> topSongs,
            @JsonProperty("daily") Map<LocalDate, Totals> daily,
            @JsonProperty("monthly") Map<Integer, Totals> monthly,
            @JsonProperty("seasonal") Map<String, Totals> seasonal,
            @JsonProperty("timePeriods") Map<String, Totals> timePeriods,
            @JsonProperty("genres") Map<String, Totals> genres,
            @JsonProperty("coverage") Coverage coverage,
            @JsonProperty("latestNightPlay") NightPlay latestNightPlay) {
        this.year = year;
        this.listeningDays = listeningDays;
        this.totalDurationSeconds = totalDurationSeconds;
        this.totalPlayCount = totalPlayCount;
        this.repeatPlayCount = repeatPlayCount;
        this.songCount = songCount;
        this.favoriteArtist = favoriteArtist;
        this.topSongs = topSongs;
        this.daily = daily;
        this.monthly = monthly;
        this.seasonal = seasonal;
        this.timePeriods = timePeriods;
        this.genres = genres;
        this.coverage = coverage;
        this.latestNightPlay = latestNightPlay;
    }

    @Data
    @NoArgsConstructor
    public static class Totals {

        /**
         * 听歌时长（秒）
         */
        private long seconds;

        private long playCount;

        @JsonCreator
        public Totals(
                @JsonProperty("seconds") long seconds,
                @JsonProperty("playCount") long playCount) {
            this.seconds = seconds;
            this.playCount = playCount;
        }

        public Totals plus(Totals other) {
            return new Totals(seconds + other.seconds, playCount + other.playCount);
        }
    }

    @Data
    @NoArgsConstructor
    public static class Track {

        private Long songId;

        private String name;

        private String artist;

        private long playCount;

        /**
         * 听歌时长（秒）
         */
        private long seconds;

        @JsonCreator
        public Track(
                @JsonProperty("songId") Long songId,
                @JsonProperty("name") String name,
                @JsonProperty("artist") String artist,
                @JsonProperty("playCount") long playCount,
                @JsonProperty("seconds") long seconds) {
            this.songId = songId;
            this.name = name;
            this.artist = artist;
            this.playCount = playCount;
            this.seconds = seconds;
        }
    }

    @Data
    @NoArgsConstructor
    public static class Artist {

        private String artist;

        private long playCount;

        /**
         * 听歌时长（秒）
         */
        private long seconds;

        @JsonCreator
        public Artist(
                @JsonProperty("artist") String artist,
                @JsonProperty("playCount") long playCount,
                @JsonProperty("seconds") long seconds) {
            this.artist = artist;
            this.playCount = playCount;
            this.seconds = seconds;
        }
    }

    @Data
    @NoArgsConstructor
    public static class NightPlay {

        private Long songId;

        private String name;

        private LocalDateTime lastPlayedAt;

        @JsonCreator
        public NightPlay(
                @JsonProperty("songId") Long songId,
                @JsonProperty("name") String name,
                @JsonProperty("lastPlayedAt") LocalDateTime lastPlayedAt) {
            this.songId = songId;
            this.name = name;
            this.lastPlayedAt = lastPlayedAt;
        }
    }

    @Data
    @NoArgsConstructor
    public static class Coverage {

        /**
         * 已追踪的播放时长（秒）
         */
        private long trackedSeconds;

        /**
         * 未拆分的播放会话时长（秒）
         */
        private long unsplitSessionSeconds;

        /**
         * 历史播放数据的时长（秒）
         */
        private long legacySeconds;

        private LocalDate firstTrackedDate;

        private LocalDate lastTrackedDate;

        /**
         * 缺少曲风信息的播放时长（秒）
         */
        private long missingGenreSeconds;

        @JsonCreator
        public Coverage(
                @JsonProperty("trackedSeconds") long trackedSeconds,
                @JsonProperty("unsplitSessionSeconds") long unsplitSessionSeconds,
                @JsonProperty("legacySeconds") long legacySeconds,
                @JsonProperty("firstTrackedDate") LocalDate firstTrackedDate,
                @JsonProperty("lastTrackedDate") LocalDate lastTrackedDate,
                @JsonProperty("missingGenreSeconds") long missingGenreSeconds) {
            this.trackedSeconds = trackedSeconds;
            this.unsplitSessionSeconds = unsplitSessionSeconds;
            this.legacySeconds = legacySeconds;
            this.firstTrackedDate = firstTrackedDate;
            this.lastTrackedDate = lastTrackedDate;
            this.missingGenreSeconds = missingGenreSeconds;
        }
    }
}
