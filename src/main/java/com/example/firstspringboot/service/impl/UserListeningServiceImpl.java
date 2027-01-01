package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.AnnualListeningRowDTO;
import com.example.firstspringboot.event.SongPlayRecorded;
import com.example.firstspringboot.mapper.AnnualListeningMapper;
import com.example.firstspringboot.mapper.AnnualReportMapper;
import com.example.firstspringboot.mapper.SongPlayEventMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.UserListeningService;
import com.example.firstspringboot.vo.AnnualListeningStatsVO;
import com.example.firstspringboot.vo.AnnualListeningStatsVO.Artist;
import com.example.firstspringboot.vo.AnnualListeningStatsVO.Coverage;
import com.example.firstspringboot.vo.AnnualListeningStatsVO.NightPlay;
import com.example.firstspringboot.vo.AnnualListeningStatsVO.Totals;
import com.example.firstspringboot.vo.AnnualListeningStatsVO.Track;
import com.example.firstspringboot.vo.AnnualPortraitVO;
import com.example.firstspringboot.vo.AnnualPortraitVO.Source;
import com.example.firstspringboot.vo.AnnualPortraitVO.Tag;
import com.example.firstspringboot.vo.AnnualReportSnapshotVO;
import com.example.firstspringboot.vo.AnnualReportSnapshotVO.Mode;
import com.example.firstspringboot.vo.ListeningReportVO;
import com.example.firstspringboot.vo.PageVO;
import com.example.firstspringboot.vo.PlayHistoryItemVO;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

@Service("userListeningService")
@NoArgsConstructor
@AllArgsConstructor
public class UserListeningServiceImpl implements UserListeningService {

    // 统计口径或快照格式发生不兼容变化时递增，旧版本仍可保留。
    private static final int VERSION = 2;
    private static final List<String> SEASONS = List.of("春", "夏", "秋", "冬");
    private static final List<String> PERIODS = List.of("深夜", "早晨", "上午", "下午", "晚上");
    private static final String UNKNOWN_GENRE = "未标注";

    @Resource
    private SongPlayEventMapper songPlayEventMapper;

    @Resource
    private AnnualListeningMapper annualListeningMapper;

    @Resource
    private AnnualReportMapper annualReportMapper;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private AnnualMessageClient annualMessageClient;

    private final Map<String, Greeting> greetings = new ConcurrentHashMap<>();

    private record Greeting(Optional<String> text, Instant expires) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public PageVO<PlayHistoryItemVO> history(int page, int pageSize, boolean deduplicate) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        if (page < 1 || pageSize < 1 || pageSize > 100) {
            throw new IllegalArgumentException("页码须大于等于1，每页条数须在1至100之间");
        }

        long total = songPlayEventMapper.countHistory(userId, deduplicate);
        long offset = (page - 1L) * pageSize;
        List<PlayHistoryItemVO> items = offset < total
                ? songPlayEventMapper.selectHistory(userId, offset, pageSize, deduplicate)
                : List.of();
        return new PageVO<>(page, pageSize, total, items);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public ListeningReportVO report() {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        ListeningReportVO.Totals totals = songPlayEventMapper.selectListeningTotals(userId);
        long seconds = totals.getTotalDurationSeconds();
        BigDecimal minutes = BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        return new ListeningReportVO(totals.getTotalPlayCount(), seconds, minutes,
                songPlayEventMapper.selectTopArtists(userId), songPlayEventMapper.selectTopSongs(userId));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public AnnualReportSnapshotVO annualReport(int year, boolean rebuild) {
        long userId = LoginUserContext.requireLoginId("请先登录");
        LocalDateTime now = now();
        validateYear(year, now.getYear());
        if (year == now.getYear()) return generate(userId, year, Mode.PREVIEW, now);

        if (!rebuild) {
            AnnualReportSnapshotVO cached = read(annualReportMapper.find(userId, year, VERSION), year, now);
            if (cached != null) return cached;
        }
        // 首次生成也要有可锁定的行。等待并发生成完成后复查，失败时占位和更新一起回滚。
        annualReportMapper.ensureRow(userId, year, VERSION);
        String previous = annualReportMapper.lock(userId, year, VERSION);
        now = now();
        if (!rebuild) {
            AnnualReportSnapshotVO cached = read(previous, year, now);
            if (cached != null) return cached;
        }
        AnnualReportSnapshotVO result = generate(userId, year, Mode.SNAPSHOT, now);
        try {
            annualReportMapper.save(userId, year, VERSION, objectMapper.writeValueAsString(result));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("年度报告保存失败", e);
        }
        return result;
    }

    private AnnualReportSnapshotVO generate(long userId, int year, Mode mode, LocalDateTime now) {
        var stats = loadStatistics(userId, year);
        boolean empty = stats.getTotalDurationSeconds() == 0 && stats.getTotalPlayCount() == 0;
        return new AnnualReportSnapshotVO(year, VERSION, mode, now, empty, stats);
    }

    private AnnualReportSnapshotVO read(String payload, int year, LocalDateTime now) {
        if (payload == null) return null;
        try {
            AnnualReportSnapshotVO report = objectMapper.readerFor(AnnualReportSnapshotVO.class)
                    .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES).readValue(payload);
            if (report == null || report.getMode() != Mode.SNAPSHOT || report.getVersion() != VERSION
                    || report.getYear() != year || report.getStats() == null || report.getStats().getYear() != year
                    || report.getGeneratedAt() == null || expired(year, report.getGeneratedAt(), now)) return null;
            return report;
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    // 跨年后还有 8 天允许补报。期间按需每小时刷新，窗口关闭后再生成一次。
    static boolean expired(int year, LocalDateTime generated, LocalDateTime now) {
        LocalDateTime cutoff = LocalDateTime.of(year + 1, 1, 1, 0, 0).plusDays(8);
        return generated.isBefore(cutoff) && (!now.isBefore(cutoff) || !now.isBefore(generated.plusHours(1)));
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(SongPlayRecorded.ZONE).truncatedTo(ChronoUnit.MILLIS);
    }

    @Override
    public AnnualListeningStatsVO statistics(int year) {
        long userId = LoginUserContext.requireLoginId("请先登录");
        validateYear(year, Year.now(SongPlayRecorded.ZONE).getValue());
        return loadStatistics(userId, year);
    }

    private AnnualListeningStatsVO loadStatistics(long userId, int year) {
        LocalDate start = LocalDate.of(year, 1, 1);
        return aggregate(year, annualListeningMapper.selectDaily(userId, start.atStartOfDay(), start.plusYears(1).atStartOfDay()));
    }

    private static void validateYear(int year, int currentYear) {
        if (year < 1970 || year > currentYear) {
            throw new IllegalArgumentException("年份应在 1970 年至今年之间");
        }
    }

    static AnnualListeningStatsVO aggregate(int year, List<AnnualListeningRowDTO> rows) {
        Map<LocalDate, Totals> daily = new TreeMap<>();
        Map<Integer, Totals> monthly = new TreeMap<>();
        Map<String, Totals> seasons = new LinkedHashMap<>();
        Map<String, Totals> periods = new LinkedHashMap<>();
        Map<String, Totals> genres = new TreeMap<>();
        Map<Long, Track> tracks = new HashMap<>();
        Map<String, Artist> artists = new HashMap<>();
        for (int month = 1; month <= 12; month++) {
            monthly.put(month, new Totals(0, 0));
        }
        SEASONS.forEach(key -> seasons.put(key, new Totals(0, 0)));
        PERIODS.forEach(key -> periods.put(key, new Totals(0, 0)));

        Totals total = new Totals(0, 0);
        long tracked = 0;
        long legacy = 0;
        LocalDate first = null;
        LocalDate last = null;
        NightPlay latest = null;
        for (AnnualListeningRowDTO row : rows) {
            LocalDate date = row.getStatDate();
            int month = date.getMonthValue();
            Totals value = new Totals(row.getSeconds(), row.getPlayCount());
            total = total.plus(value);
            daily.merge(date, value, Totals::plus);
            monthly.merge(month, value, Totals::plus);
            // 3–5 月为春季，12 月与当年的 1、2 月同属冬季。
            seasons.merge(SEASONS.get(((month + 9) % 12) / 3), value, Totals::plus);
            periods.merge(period(row.getHourOfDay()), value, Totals::plus);
            String genre = row.getGenre() == null || row.getGenre().isBlank() ? UNKNOWN_GENRE : row.getGenre().strip();
            genres.merge(genre, value, Totals::plus);
            addSong(tracks, artists, row);

            legacy += row.getLegacySeconds();
            tracked += row.getTrackedSeconds();
            if (row.getTrackedSeconds() > 0) {
                if (first == null || date.isBefore(first)) first = date;
                if (last == null || date.isAfter(last)) last = date;
                if (row.getHourOfDay() < 5 && row.getLastPlayedAt() != null) {
                    NightPlay candidate = new NightPlay(row.getSongId(), row.getName(), row.getLastPlayedAt());
                    if (latest == null || NIGHT_ORDER.compare(candidate, latest) > 0) latest = candidate;
                }
            }
        }

        // 每首歌全年首次有效播放不计复听，短听和榜单截断不影响复听次数。
        long repeatPlayCount = tracks.values().stream().mapToLong(song -> Math.max(0L, song.getPlayCount() - 1)).sum();
        List<Track> top = tracks.values().stream().filter(song -> song.getPlayCount() > 0)
                .sorted(Comparator.comparingLong(Track::getPlayCount).reversed()
                        .thenComparing(Comparator.comparingLong(Track::getSeconds).reversed())
                        .thenComparing(Track::getSongId))
                .limit(10).toList();
        Artist favorite = artists.values().stream().filter(artist -> artist.getPlayCount() > 0)
                .min(Comparator.comparingLong(Artist::getPlayCount).reversed()
                        .thenComparing(Comparator.comparingLong(Artist::getSeconds).reversed())
                        .thenComparing(Artist::getArtist)).orElse(null);
        Coverage coverage = new Coverage(tracked, total.getSeconds() - tracked - legacy, legacy, first, last,
                genres.getOrDefault(UNKNOWN_GENRE, new Totals(0, 0)).getSeconds());
        int listeningDays = (int) daily.values().stream().filter(day -> day.getSeconds() > 0).count();
        return new AnnualListeningStatsVO(year, listeningDays, total.getSeconds(), total.getPlayCount(), repeatPlayCount,
                tracks.size(), favorite, top, daily, monthly, seasons, periods, genres, coverage, latest);
    }

    private static final Comparator<NightPlay> NIGHT_ORDER = Comparator
            .comparing((NightPlay play) -> play.getLastPlayedAt().toLocalTime())
            .thenComparing(NightPlay::getLastPlayedAt).thenComparing(NightPlay::getSongId);

    private static String period(int hour) {
        if (hour < 5) return "深夜";
        if (hour < 9) return "早晨";
        if (hour < 12) return "上午";
        if (hour < 18) return "下午";
        return "晚上";
    }

    private static void addSong(Map<Long, Track> tracks, Map<String, Artist> artists, AnnualListeningRowDTO row) {
        String artist = row.getArtist() == null ? "" : row.getArtist().strip();
        Track track = new Track(row.getSongId(), row.getName(), artist, row.getPlayCount(), row.getSeconds());
        tracks.merge(row.getSongId(), track, (a, b) -> new Track(a.getSongId(), a.getName(), a.getArtist(),
                a.getPlayCount() + b.getPlayCount(), a.getSeconds() + b.getSeconds()));
        if (!artist.isEmpty() && !"未知歌手".equals(artist)) {
            artists.merge(artist, new Artist(artist, row.getPlayCount(), row.getSeconds()),
                    (a, b) -> new Artist(artist, a.getPlayCount() + b.getPlayCount(), a.getSeconds() + b.getSeconds()));
        }
    }

    @Override
    public AnnualPortraitVO describe(AnnualListeningStatsVO stats) {
        long plays = stats.getTotalPlayCount();
        long seconds = stats.getTotalDurationSeconds();
        if (plays == 0 && seconds == 0) {
            return new AnnualPortraitVO(false, List.of(), "这一年还没有听歌记录。下次想听什么？", Source.TEMPLATE);
        }
        String summary = "%d 年，你有 %d 天在听歌，有效播放 %d 次。"
                .formatted(stats.getYear(), stats.getListeningDays(), plays);
        if (stats.getListeningDays() < 3 || plays < 10) {
            return new AnnualPortraitVO(false, List.of(), summary + "听满 3 天且有效播放达到 10 次后，就能看到音乐画像。", Source.TEMPLATE);
        }

        var tags = new ArrayList<Tag>();
        long night = stats.getTimePeriods().get("深夜").getSeconds();
        boolean late = night * 100 >= seconds * 30;
        tags.add(new Tag("NIGHT", late ? "深夜听众" : "非深夜为主", night, seconds,
                "北京时间 00:00 至 05:00 前的收听时长占全年收听时长的 " + percent(night, seconds) + "。"));
        long repeats = stats.getRepeatPlayCount();
        boolean loyal = repeats * 2 >= plays;
        tags.add(new Tag("REPLAY", loyal ? "循环听众" : "探索听众", repeats, plays,
                "每首歌扣除本年首次有效播放，复听 " + repeats + " 次，占有效播放的 " + percent(repeats, plays) + "。"));
        addGenre(stats, tags);

        String draft = late
                ? (loyal ? "愿熟悉的旋律陪你度过静谧的夜晚。" : "愿你在夜色里遇见让人心动的新声音。")
                : (loyal ? "愿你每次重听喜欢的歌，都能听见新的细节。" : "愿新的旋律带给你意想不到的惊喜。");
        var polished = greeting(draft);
        return new AnnualPortraitVO(true, List.copyOf(tags), summary + polished.orElse(draft),
                polished.isPresent() ? Source.AI : Source.TEMPLATE);
    }

    private static void addGenre(AnnualListeningStatsVO stats, List<Tag> tags) {
        long known = stats.getTotalDurationSeconds() - stats.getCoverage().getMissingGenreSeconds();
        if (known * 2 < stats.getTotalDurationSeconds()) return;
        long highest = stats.getGenres().entrySet().stream().filter(e -> !"未标注".equals(e.getKey()))
                .mapToLong(e -> e.getValue().getSeconds()).max().orElse(0);
        var leaders = stats.getGenres().entrySet().stream()
                .filter(e -> !"未标注".equals(e.getKey()) && e.getValue().getSeconds() == highest)
                .map(Map.Entry::getKey).toList();
        boolean favorite = leaders.size() == 1 && highest * 2 >= known;
        tags.add(new Tag("GENRE", favorite ? "偏爱" + leaders.get(0) : "多元曲风", highest, known,
                "在已标注曲风的收听时长中，" + (favorite ? leaders.get(0) : "占比最高的曲风")
                        + "占 " + percent(highest, known) + "。"));
    }

    private static String percent(long part, long total) {
        return String.format(Locale.ROOT, "%.1f%%", part * 100.0 / total);
    }

    // 仅四种固定草稿。相同草稿共用润色结果，不缓存用户数据，失败后短暂退避。
    private Optional<String> greeting(String draft) {
        return greetings.compute(draft, (key, prior) -> {
            if (prior != null && Instant.now().isBefore(prior.expires())) return prior;
            var result = annualMessageClient.polish(key);
            return new Greeting(result, Instant.now().plusSeconds(result.isPresent() ? 86400 : 60));
        }).text();
    }
}
