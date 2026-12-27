package com.example.firstspringboot.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record AnnualListeningStats(
        int year, int listeningDays, long totalDurationSeconds, long totalPlayCount, long repeatPlayCount, int songCount,
        Artist favoriteArtist, List<Track> topSongs, Map<LocalDate, Totals> daily,
        Map<Integer, Totals> monthly, Map<String, Totals> seasonal,
        Map<String, Totals> timePeriods, Map<String, Totals> genres,
        Coverage coverage, NightPlay latestNightPlay) {

    public record Totals(long seconds, long playCount) {
        public Totals plus(Totals other) {
            return new Totals(seconds + other.seconds, playCount + other.playCount);
        }
    }

    public record Track(Long songId, String name, String artist, long playCount, long seconds) {}
    public record Artist(String artist, long playCount, long seconds) {}
    public record NightPlay(Long songId, String name, LocalDateTime lastPlayedAt) {}
    public record Coverage(long trackedSeconds, long unsplitSessionSeconds, long legacySeconds,
                           LocalDate firstTrackedDate, LocalDate lastTrackedDate, long missingGenreSeconds) {}
}
