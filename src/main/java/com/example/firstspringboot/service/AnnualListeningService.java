package com.example.firstspringboot.service;

import com.example.firstspringboot.mapper.AnnualListeningMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.vo.AnnualListeningRow;
import com.example.firstspringboot.vo.AnnualListeningStats;
import com.example.firstspringboot.vo.AnnualListeningStats.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Year;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class AnnualListeningService {
    private static final Totals ZERO = new Totals(0, 0);
    private static final List<String> SEASONS = List.of("春", "夏", "秋", "冬");
    private static final List<String> PERIODS = List.of("深夜", "早晨", "上午", "下午", "晚上");
    private static final String UNKNOWN_GENRE = "未标注";
    private final AnnualListeningMapper mapper;

    public AnnualListeningStats statistics(int year) {
        long userId = LoginUserContext.requireLoginId("请先登录");
        validateYear(year, Year.now(SongPlayRecorded.ZONE).getValue());
        LocalDate start = LocalDate.of(year, 1, 1);
        return aggregate(year, mapper.selectDaily(userId, start.atStartOfDay(), start.plusYears(1).atStartOfDay()));
    }

    static void validateYear(int year, int currentYear) {
        if (year < 1970 || year > currentYear) {
            throw new IllegalArgumentException("年份应在 1970 年至今年之间");
        }
    }

    static AnnualListeningStats aggregate(int year, List<AnnualListeningRow> rows) {
        Map<LocalDate, Totals> daily = new TreeMap<>();
        Map<Integer, Totals> monthly = new TreeMap<>();
        Map<String, Totals> seasons = new LinkedHashMap<>();
        Map<String, Totals> periods = new LinkedHashMap<>();
        Map<String, Totals> genres = new TreeMap<>();
        Map<Long, Track> tracks = new HashMap<>();
        Map<String, Artist> artists = new HashMap<>();
        for (int month = 1; month <= 12; month++) monthly.put(month, ZERO);
        SEASONS.forEach(key -> seasons.put(key, ZERO));
        PERIODS.forEach(key -> periods.put(key, ZERO));

        Totals total = ZERO;
        long tracked = 0;
        long legacy = 0;
        LocalDate first = null;
        LocalDate last = null;
        NightPlay latest = null;
        for (AnnualListeningRow row : rows) {
            LocalDate date = row.statDate();
            int month = date.getMonthValue();
            Totals value = new Totals(row.seconds(), row.playCount());
            total = total.plus(value);
            daily.merge(date, value, Totals::plus);
            monthly.merge(month, value, Totals::plus);
            // 3–5 月为春季，12 月与当年的 1、2 月同属冬季。
            seasons.merge(SEASONS.get(((month + 9) % 12) / 3), value, Totals::plus);
            periods.merge(period(row.hourOfDay()), value, Totals::plus);
            String genre = row.genre() == null || row.genre().isBlank() ? UNKNOWN_GENRE : row.genre().strip();
            genres.merge(genre, value, Totals::plus);
            addSong(tracks, artists, row);

            legacy += row.legacySeconds();
            tracked += row.trackedSeconds();
            if (row.trackedSeconds() > 0) {
                if (first == null || date.isBefore(first)) first = date;
                if (last == null || date.isAfter(last)) last = date;
                if (row.hourOfDay() < 5 && row.lastPlayedAt() != null) {
                    NightPlay candidate = new NightPlay(row.songId(), row.name(), row.lastPlayedAt());
                    if (latest == null || NIGHT_ORDER.compare(candidate, latest) > 0) latest = candidate;
                }
            }
        }

        // 每首歌全年首次有效播放不计复听，短听和榜单截断不影响复听次数。
        long repeatPlayCount = tracks.values().stream().mapToLong(song -> Math.max(0L, song.playCount() - 1)).sum();
        List<Track> top = tracks.values().stream().filter(song -> song.playCount() > 0)
                .sorted(Comparator.comparingLong(Track::playCount).reversed()
                        .thenComparing(Comparator.comparingLong(Track::seconds).reversed())
                        .thenComparing(Track::songId))
                .limit(10).toList();
        Artist favorite = artists.values().stream().filter(artist -> artist.playCount() > 0)
                .min(Comparator.comparingLong(Artist::playCount).reversed()
                        .thenComparing(Comparator.comparingLong(Artist::seconds).reversed())
                        .thenComparing(Artist::artist)).orElse(null);
        Coverage coverage = new Coverage(tracked, total.seconds() - tracked - legacy, legacy, first, last,
                genres.getOrDefault(UNKNOWN_GENRE, ZERO).seconds());
        int listeningDays = (int) daily.values().stream().filter(day -> day.seconds() > 0).count();
        return new AnnualListeningStats(year, listeningDays, total.seconds(), total.playCount(), repeatPlayCount,
                tracks.size(), favorite, top, daily, monthly, seasons, periods, genres, coverage, latest);
    }

    private static final Comparator<NightPlay> NIGHT_ORDER = Comparator
            .comparing((NightPlay play) -> play.lastPlayedAt().toLocalTime())
            .thenComparing(NightPlay::lastPlayedAt).thenComparing(NightPlay::songId);

    private static String period(int hour) {
        if (hour < 5) return "深夜";
        if (hour < 9) return "早晨";
        if (hour < 12) return "上午";
        if (hour < 18) return "下午";
        return "晚上";
    }

    private static void addSong(Map<Long, Track> tracks, Map<String, Artist> artists, AnnualListeningRow row) {
        String artist = row.artist() == null ? "" : row.artist().strip();
        Track track = new Track(row.songId(), row.name(), artist, row.playCount(), row.seconds());
        tracks.merge(row.songId(), track, (a, b) -> new Track(a.songId(), a.name(), a.artist(),
                a.playCount() + b.playCount(), a.seconds() + b.seconds()));
        if (!artist.isEmpty() && !"未知歌手".equals(artist)) {
            artists.merge(artist, new Artist(artist, row.playCount(), row.seconds()),
                    (a, b) -> new Artist(artist, a.playCount() + b.playCount(), a.seconds() + b.seconds()));
        }
    }
}
