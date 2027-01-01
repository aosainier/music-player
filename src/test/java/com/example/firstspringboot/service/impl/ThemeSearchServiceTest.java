package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.LyricExcerptDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.mapper.SongLyricMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.utils.ThemeIntentMatcher;
import com.example.firstspringboot.vo.SongRecommendationVO;
import com.example.firstspringboot.vo.ThemeSearchVO.Intent;
import com.example.firstspringboot.exception.UnauthorizedException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ThemeSearchServiceTest {

    @Mock
    private SongMapper songs;
    @Mock
    private SongLyricMapper lyrics;
    @Mock
    private ThemeSemanticClient semantic;

    @InjectMocks
    private SongRecommendationServiceImpl service;

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(1L, null, List.of()));
    }

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void anonymousSearchIsRejectedBeforeQuerying() {
        SecurityContextHolder.clearContext();
        assertThrows(UnauthorizedException.class, () -> service.searchTheme("jazz", 12));
        verifyNoInteractions(songs, lyrics, semantic);
    }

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
        when(lyrics.selectManualLyricExcerpts(any())).thenReturn(List.of());
        when(semantic.search(anyString(), anyInt())).thenReturn(Map.of());

        var result = service.searchTheme("适合晚上一个人散步听的舒缓中文歌", 12);
        assertEquals(List.of(1L), result.getSongs().stream().map(SongRecommendationVO::getSong)
                .map(song -> song.getId()).toList());
        assertTrue(result.getSongs().get(0).getReason().contains("中文语种线索"));
    }

    @Test
    void semanticScoresDoNotOverrideVisibilityOrExplicitLanguage() {
        var visible = song(1, "星空", "中文");
        var foreign = song(2, "Midnight", "English");
        var hidden = song(3, "星空", "中文");
        hidden.setPublishStatus(SongPublishStatus.OFFLINE);
        when(songs.selectList(any())).thenReturn(List.of(visible, foreign, hidden));
        when(lyrics.selectManualLyricExcerpts(any())).thenReturn(List.of());
        when(semantic.search(anyString(), anyInt())).thenReturn(Map.of(1L, 0.85, 2L, 0.99, 3L, 1.0));

        var result = service.searchTheme("想听夜晚的中文歌", 1);
        assertEquals(1L, result.getSongs().get(0).getSong().getId());
        assertTrue(result.getSongs().get(0).getReason().contains("语义相似"));
    }

    @Test
    void trustedLyricCanSupportChineseLanguageWithoutGenreTag() {
        var song = song(1, "月光", "舒缓");
        when(songs.selectList(any())).thenReturn(List.of(song));
        when(lyrics.selectManualLyricExcerpts(any()))
                .thenReturn(List.of(new LyricExcerptDTO(1L, "安静的夜晚月光洒下。")));
        when(semantic.search(anyString(), anyInt())).thenReturn(Map.of());
        assertEquals(1, service.searchTheme("夜晚的舒缓中文歌", 12).getSongs().size());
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
