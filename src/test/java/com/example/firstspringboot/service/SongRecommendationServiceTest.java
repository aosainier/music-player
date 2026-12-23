package com.example.firstspringboot.service;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongRecommendationMapper;
import com.example.firstspringboot.vo.SongRecommendationVO;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SongRecommendationServiceTest {
    private final SongMapper songs = mock(SongMapper.class);
    private final SongRecommendationMapper signals = mock(SongRecommendationMapper.class);
    private final SongRecommendationIndex index = mock(SongRecommendationIndex.class);
    private final SongRecommendationService service = new SongRecommendationService(songs, signals, index);

    @Test
    void coldStartDoesNotReadAnotherUsersBehavior() {
        when(songs.selectList(any())).thenReturn(List.of(song(2, "artist", "rock")));
        assertEquals(List.of(2L), ids(service.daily(null, 5)));
        verifyNoInteractions(signals, index);
    }

    @Test
    void explicitSemanticWithoutIndexReturnsEmpty() {
        when(songs.selectById(1L)).thenReturn(song(1, "artist", "rock"));
        when(index.neighbors(SongRecommendationIndex.SEMANTIC, List.of(1L))).thenReturn(Map.of());
        assertTrue(service.similar(1L, "semantic", 5).isEmpty());
        verify(songs, never()).selectList(any());
    }

    @Test
    void hiddenSeedIsNotUsedForOfflineRecommendations() {
        Song hidden = song(1, "artist", "rock");
        hidden.setPublishStatus(SongPublishStatus.OFFLINE);
        when(songs.selectById(1L)).thenReturn(hidden);
        assertTrue(service.similar(1L, "itemcf", 5).isEmpty());
        verifyNoInteractions(index);
    }

    @Test
    void collaborativeResultsUsePublicCandidateOrderByScore() {
        when(songs.selectById(1L)).thenReturn(song(1, "artist", "rock"));
        when(index.neighbors(SongRecommendationIndex.ITEM_CF, List.of(1L)))
                .thenReturn(Map.of(1L, Map.of(2L, 0.2, 3L, 0.8, 4L, 1.0)));
        // The visibility-filtered SQL returns only the public songs 2 and 3.
        when(songs.selectList(any())).thenReturn(List.of(song(2, "a", "jazz"), song(3, "b", "rock")));
        assertEquals(List.of(3L, 2L), ids(service.similar(1L, "itemcf", 5)));
    }

    private static Song song(long id, String artist, String genre) {
        Song song = new Song();
        song.setId(id);
        song.setArtist(artist);
        song.setGenre(genre);
        song.setPlayCount(100L);
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.ONLINE);
        return song;
    }

    private static List<Long> ids(List<SongRecommendationVO> results) {
        return results.stream().map(item -> item.song().getId()).toList();
    }
}
