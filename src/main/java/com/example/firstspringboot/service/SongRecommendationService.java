package com.example.firstspringboot.service;

import com.example.firstspringboot.common.SongVisibility;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongRecommendationMapper;
import com.example.firstspringboot.vo.SongRecommendationVO;
import com.example.firstspringboot.vo.SongVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class SongRecommendationService {
    private static final int POPULAR_POOL = 200;
    private static final int MAX_SEEDS = 20;
    private final SongMapper songs;
    private final SongRecommendationMapper signals;
    private final SongRecommendationIndex index;

    public List<SongRecommendationVO> daily(Long userId, int limit) {
        validateLimit(limit);
        List<Song> popular = songs.selectList(SongVisibility.publicQuery()
                .orderByDesc(Song::getPlayCount, Song::getId).last("LIMIT " + POPULAR_POOL));
        Map<Long, Double> weights = new HashMap<>();
        if (userId != null) {
            signals.recentPlays(userId).forEach(play -> weights.put(play.songId(),
                    Math.min(5, play.plays()) / (1.0 + Math.max(0, play.daysAgo()) / 7.0)));
            signals.recentLikes(userId).forEach(id -> weights.merge(id, 4.0, Double::sum));
        }
        if (weights.isEmpty()) {
            return popular.stream().limit(limit)
                    .map(song -> new SongRecommendationVO(SongVO.from(song), "热门歌曲", popularity(song))).toList();
        }

        Map<Long, Song> publicSeeds = loadSongs(weights.keySet());
        weights.keySet().retainAll(publicSeeds.keySet());
        if (weights.isEmpty()) {
            return popular.stream().limit(limit)
                    .map(song -> new SongRecommendationVO(SongVO.from(song), "热门歌曲", popularity(song))).toList();
        }
        List<Long> seedIds = weights.keySet().stream()
                .sorted(Comparator.<Long>comparingDouble(weights::get).reversed().thenComparingLong(Long::longValue))
                .limit(MAX_SEEDS).toList();
        List<Song> seeds = seedIds.stream().map(publicSeeds::get).toList();
        Map<Long, Map<Long, Double>> neighbors = index.neighbors(SongRecommendationIndex.ITEM_CF, seedIds);
        Map<Long, Double> cfAffinity = new HashMap<>();
        double strongest = weights.get(seedIds.get(0));
        for (Long id : seedIds) {
            neighbors.getOrDefault(id, Map.of()).forEach((candidate, similarity) ->
                    cfAffinity.merge(candidate, similarity * weights.get(id) / strongest, Math::max));
        }
        // Include matching artists/genres even if their songs are outside the popularity pool.
        Map<Long, Song> candidates = new LinkedHashMap<>();
        popular.forEach(song -> candidates.put(song.getId(), song));
        matchingSongs(seeds).forEach(song -> candidates.put(song.getId(), song));
        candidates.putAll(loadSongs(cfAffinity.keySet()));
        Map<String, Double> artistWeights = preference(seeds, weights, Song::getArtist);
        Map<String, Double> genreWeights = preference(seeds, weights, Song::getGenre);
        List<SongRecommendationVO> ranked = new ArrayList<>();
        for (Song song : candidates.values()) {
            double artist = artistWeights.getOrDefault(normalize(song.getArtist()), 0.0);
            double genre = genreWeights.getOrDefault(normalize(song.getGenre()), 0.0);
            double cf = cfAffinity.getOrDefault(song.getId(), 0.0);
            double score = 0.4 * artist + 0.25 * genre + 0.3 * cf + 0.05 * popularity(song);
            if (weights.containsKey(song.getId())) score *= 0.15;
            String reason = cf > 0 && cf >= Math.max(artist, genre) ? "相似听众也喜欢"
                    : artist > 0 ? "你偏爱的歌手" : genre > 0 ? "你常听的曲风" : "热门歌曲";
            ranked.add(new SongRecommendationVO(SongVO.from(song), reason, score));
        }
        return sorted(ranked, limit);
    }

    public List<SongRecommendationVO> similar(long songId, String strategy, int limit) {
        validateLimit(limit);
        if (!Set.of("hybrid", "rules", "itemcf", "semantic").contains(strategy)) {
            throw new IllegalArgumentException("不支持的推荐策略");
        }
        Song seed = songs.selectById(songId);
        if (!SongVisibility.isPubliclyVisible(seed)) return List.of();
        boolean hybrid = "hybrid".equals(strategy);
        Map<Long, Double> cf = hybrid || "itemcf".equals(strategy)
                ? index.neighbors(SongRecommendationIndex.ITEM_CF, List.of(songId)).getOrDefault(songId, Map.of())
                : Map.of();
        Map<Long, Double> semantic = hybrid || "semantic".equals(strategy)
                ? index.neighbors(SongRecommendationIndex.SEMANTIC, List.of(songId)).getOrDefault(songId, Map.of())
                : Map.of();
        Map<Long, Song> candidates = new LinkedHashMap<>();
        if (hybrid || "rules".equals(strategy)) {
            matchingSongs(List.of(seed)).forEach(song -> candidates.put(song.getId(), song));
        }
        candidates.putAll(loadSongs(cf.keySet()));
        candidates.putAll(loadSongs(semantic.keySet()));
        candidates.remove(songId);

        List<SongRecommendationVO> ranked = new ArrayList<>();
        for (Song candidate : candidates.values()) {
            boolean sameArtist = matches(seed.getArtist(), candidate.getArtist());
            boolean sameGenre = matches(seed.getGenre(), candidate.getGenre());
            double rule = (sameArtist ? 0.65 : 0) + (sameGenre ? 0.35 : 0);
            double collaborative = cf.getOrDefault(candidate.getId(), 0.0);
            double content = semantic.getOrDefault(candidate.getId(), 0.0);
            double score = switch (strategy) {
                case "rules" -> rule;
                case "itemcf" -> collaborative;
                case "semantic" -> content;
                default -> (0.45 * rule + 0.35 * collaborative + 0.2 * content)
                        / (0.45 + (cf.isEmpty() ? 0 : 0.35) + (semantic.isEmpty() ? 0 : 0.2));
            };
            if (score <= 0) continue;
            String reason = switch (strategy) {
                case "itemcf" -> "相似听众也喜欢";
                case "semantic" -> "歌曲内容相似";
                default -> sameArtist ? "同一歌手" : sameGenre ? "相似曲风"
                        : collaborative > 0 ? "相似听众也喜欢" : "歌曲内容相似";
            };
            ranked.add(new SongRecommendationVO(SongVO.from(candidate), reason, score));
        }
        if (hybrid && ranked.isEmpty()) {
            return songs.selectList(SongVisibility.publicQuery().ne(Song::getId, songId)
                    .orderByDesc(Song::getPlayCount, Song::getId).last("LIMIT " + limit))
                    .stream().map(song -> new SongRecommendationVO(SongVO.from(song), "热门歌曲", popularity(song))).toList();
        }
        return sorted(ranked, limit);
    }

    private List<Song> matchingSongs(List<Song> seeds) {
        List<String> artists = seeds.stream().map(Song::getArtist).filter(SongRecommendationService::known).distinct().toList();
        List<String> genres = seeds.stream().map(Song::getGenre).filter(SongRecommendationService::known).distinct().toList();
        if (artists.isEmpty() && genres.isEmpty()) return List.of();
        var query = SongVisibility.publicQuery().and(match -> {
            if (!artists.isEmpty()) match.in(Song::getArtist, artists);
            if (!genres.isEmpty()) {
                if (!artists.isEmpty()) match.or();
                match.in(Song::getGenre, genres);
            }
        });
        return songs.selectList(query.orderByDesc(Song::getPlayCount, Song::getId).last("LIMIT 300"));
    }

    private Map<Long, Song> loadSongs(Set<Long> ids) {
        Map<Long, Song> result = new HashMap<>();
        if (!ids.isEmpty()) {
            songs.selectList(SongVisibility.publicQuery().in(Song::getId, ids))
                    .forEach(song -> result.put(song.getId(), song));
        }
        return result;
    }

    private static Map<String, Double> preference(List<Song> seeds, Map<Long, Double> weights,
                                                   Function<Song, String> attribute) {
        Map<String, Double> preference = new HashMap<>();
        for (Song seed : seeds) {
            String value = attribute.apply(seed);
            if (known(value)) preference.merge(normalize(value), weights.get(seed.getId()), Double::sum);
        }
        double ceiling = preference.values().stream().mapToDouble(Double::doubleValue).max().orElse(1);
        preference.replaceAll((value, weight) -> weight / ceiling);
        return preference;
    }

    private static boolean known(String value) {
        return value != null && !value.isBlank() && !Set.of("未知歌手", "未知", "unknown").contains(normalize(value));
    }

    private static boolean matches(String first, String second) {
        return known(first) && known(second) && normalize(first).equals(normalize(second));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }

    private static double popularity(Song song) {
        long count = song.getPlayCount() == null ? 0 : Math.max(0, song.getPlayCount());
        return Math.min(1, Math.log1p(count) / Math.log1p(10_000));
    }

    private static List<SongRecommendationVO> sorted(List<SongRecommendationVO> items, int limit) {
        return items.stream().sorted(Comparator.comparingDouble(SongRecommendationVO::score).reversed()
                        .thenComparing(item -> item.song().getId()))
                .limit(limit).toList();
    }

    private static void validateLimit(int limit) {
        if (limit < 1 || limit > 50) throw new IllegalArgumentException("推荐数量须在 1 到 50 之间");
    }
}
