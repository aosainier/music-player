package com.example.firstspringboot.service;

import com.example.firstspringboot.common.SongVisibility;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.ThemeSongMapper;
import com.example.firstspringboot.vo.SongRecommendationVO;
import com.example.firstspringboot.vo.SongVO;
import com.example.firstspringboot.vo.ThemeSearchVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ThemeSearchService {
    private static final int CANDIDATE_LIMIT = 200;
    private final SongMapper songs;
    private final ThemeSongMapper lyrics;
    private final ThemeSemanticClient semantic;

    public ThemeSearchVO search(String query, int limit) {
        if (query == null || query.isBlank() || query.length() > 200 || limit < 1 || limit > 30) {
            throw new IllegalArgumentException("主题和推荐数量不符合要求");
        }
        query = query.strip();
        var intent = ThemeIntentMatcher.parse(query);
        Map<Long, Double> similarities = semantic.search(query, CANDIDATE_LIMIT);
        Map<Long, Song> candidates = new LinkedHashMap<>();
        if (!similarities.isEmpty()) {
            addPublic(candidates, songs.selectList(SongVisibility.publicQuery().in(Song::getId, similarities.keySet())));
        }

        List<String> terms = ThemeIntentMatcher.candidateTerms(intent, query);
        if (!terms.isEmpty()) {
            var queryWrapper = SongVisibility.publicQuery().and(match -> {
                for (String term : terms) {
                    match.or().like(Song::getName, term)
                            .or().like(Song::getArtist, term)
                            .or().like(Song::getAlbum, term)
                            .or().like(Song::getGenre, term);
                }
            });
            addPublic(candidates, songs.selectList(queryWrapper
                    .orderByDesc(Song::getPlayCount, Song::getId).last("LIMIT " + CANDIDATE_LIMIT)));
        }
        // Also consider songs whose matching evidence exists in lyric text alone, within a bounded pool.
        addPublic(candidates, songs.selectList(SongVisibility.publicQuery()
                .orderByDesc(Song::getPlayCount, Song::getId).last("LIMIT " + CANDIDATE_LIMIT)));

        Map<Long, String> excerpts = new HashMap<>();
        if (!candidates.isEmpty()) {
            for (ThemeSongMapper.LyricExcerpt row : lyrics.manualLyricExcerpts(candidates.keySet())) {
                excerpts.put(row.songId(), row.excerpt());
            }
        }
        List<SongRecommendationVO> ranked = new ArrayList<>();
        for (Song song : candidates.values()) {
            ThemeIntentMatcher.Match match = ThemeIntentMatcher.score(intent, query, song,
                    excerpts.get(song.getId()), similarities.get(song.getId()));
            if (match != null) ranked.add(new SongRecommendationVO(SongVO.from(song), match.reason(), match.score()));
        }
        ranked.sort(Comparator.comparingDouble(SongRecommendationVO::score).reversed()
                .thenComparing(item -> item.song().getId()));
        return new ThemeSearchVO(ThemeIntentMatcher.title(intent, query), intent,
                ranked.stream().limit(limit).toList());
    }

    private static void addPublic(Map<Long, Song> candidates, List<Song> rows) {
        for (Song song : rows) {
            if (SongVisibility.isPubliclyVisible(song)) candidates.put(song.getId(), song);
        }
    }
}
