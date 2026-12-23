package com.example.firstspringboot.service;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.ThemeSongMapper;
import com.example.firstspringboot.vo.SongRecommendationVO;
import com.example.firstspringboot.vo.ThemeSearchVO.Intent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ThemeSearchServiceTest {
    private final SongMapper songs = mock(SongMapper.class);
    private final ThemeSongMapper lyrics = mock(ThemeSongMapper.class);
    private final ThemeSemanticClient semantic = mock(ThemeSemanticClient.class);
    private final ThemeSearchService service = new ThemeSearchService(songs, lyrics, semantic);

    @Test
    void extractsNaturalLanguageIntent() {
        var intent = ThemeIntentMatcher.parse("适合晚上一个人散步听的舒缓中文歌");
        assertEquals(new Intent("中文", "舒缓", "夜晚散步", "放松"), intent);
    }

    @Test
    void ruleFallbackRejectsUnrelatedHiddenAndUnsupportedLanguage() {
        var calm = song(1, "月光下", "中文 舒缓 民谣");
        var fast = song(2, "跑起来", "中文 快节奏");
        var english = song(3, "Soft rain", "English ambient");
        var unknown = song(4, "夜色", "舒缓");
        var hidden = song(5, "月光", "中文 舒缓");
        hidden.setPublishStatus(SongPublishStatus.OFFLINE);
        when(songs.selectList(any())).thenReturn(List.of(english, fast, calm, unknown, hidden));
        when(lyrics.manualLyricExcerpts(any())).thenReturn(List.of());
        when(semantic.search(anyString(), anyInt())).thenReturn(Map.of());

        var result = service.search("适合晚上一个人散步听的舒缓中文歌", 12);
        assertEquals(List.of(1L), result.songs().stream().map(SongRecommendationVO::song)
                .map(song -> song.getId()).toList());
        assertTrue(result.songs().get(0).reason().contains("中文语种线索"));
    }

    @Test
    void semanticScoresDoNotOverrideVisibilityOrExplicitLanguage() {
        var visible = song(1, "星空", "中文");
        var foreign = song(2, "Midnight", "English");
        var hidden = song(3, "星空", "中文");
        hidden.setPublishStatus(SongPublishStatus.OFFLINE);
        when(songs.selectList(any())).thenReturn(List.of(visible, foreign, hidden));
        when(lyrics.manualLyricExcerpts(any())).thenReturn(List.of());
        when(semantic.search(anyString(), anyInt())).thenReturn(Map.of(1L, 0.85, 2L, 0.99, 3L, 1.0));

        var result = service.search("想听夜晚的中文歌", 1);
        assertEquals(1L, result.songs().get(0).song().getId());
        assertTrue(result.songs().get(0).reason().contains("语义相似"));
    }

    @Test
    void trustedLyricCanSupportChineseLanguageWithoutGenreTag() {
        var song = song(1, "月光", "舒缓");
        when(songs.selectList(any())).thenReturn(List.of(song));
        when(lyrics.manualLyricExcerpts(any()))
                .thenReturn(List.of(new ThemeSongMapper.LyricExcerpt(1L, "安静的夜晚月光洒下。")));
        when(semantic.search(anyString(), anyInt())).thenReturn(Map.of());
        assertEquals(1, service.search("夜晚的舒缓中文歌", 12).songs().size());
    }

    private static Song song(long id, String name, String genre) {
        Song song = new Song();
        song.setId(id);
        song.setName(name);
        song.setGenre(genre);
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.ONLINE);
        return song;
    }
}
