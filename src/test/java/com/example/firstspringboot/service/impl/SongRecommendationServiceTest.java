package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.mapper.SongLikeMapper;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.SongPlayEventMapper;
import com.example.firstspringboot.vo.SongRecommendationVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SongRecommendationServiceTest {
    @Mock
    private SongMapper songs;
    @Mock
    private SongPlayEventMapper songPlayEventMapper;
    @Mock
    private SongLikeMapper songLikeMapper;
    @Mock
    private RedisTemplate<String, String> redisTemplate;
    @Mock
    private HashOperations<String, String, String> hashOperations;
    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();
    @InjectMocks
    private SongRecommendationServiceImpl service;

    @Test
    void coldStartDoesNotReadAnotherUsersBehavior() {
        when(songs.selectList(any())).thenReturn(List.of(song(2, "artist", "rock")));
        assertEquals(List.of(2L), ids(service.daily(null, 5)));
        verifyNoInteractions(songPlayEventMapper, songLikeMapper, redisTemplate);
    }

    @Test
    void dailyChecksBothSignalsForTheSameUserBeforeFallingBackToPopular() {
        when(songs.selectList(any())).thenReturn(List.of(song(2, "artist", "rock")));

        assertEquals(List.of(2L), ids(service.daily(42L, 5)));
        verify(songPlayEventMapper).selectRecentPlays(42L);
        verify(songLikeMapper).selectRecentLikes(42L);
        verifyNoInteractions(redisTemplate);
    }

    @Test
    void explicitSemanticWithoutIndexReturnsEmpty() {
        when(songs.selectById(1L)).thenReturn(song(1, "artist", "rock"));
        when(redisTemplate.<String, String>opsForHash()).thenReturn(hashOperations);
        when(hashOperations.multiGet("recommend:semantic:v1", List.of("1"))).thenReturn(List.of());
        assertTrue(service.similar(1L, "semantic", 5).isEmpty());
        verify(songs, never()).selectList(any());
    }

    @Test
    void hiddenSeedIsNotUsedForOfflineRecommendations() {
        Song hidden = song(1, "artist", "rock");
        hidden.setPublishStatus(SongPublishStatus.OFFLINE);
        when(songs.selectById(1L)).thenReturn(hidden);
        assertTrue(service.similar(1L, "itemcf", 5).isEmpty());
        verifyNoInteractions(redisTemplate);
    }

    @Test
    void collaborativeResultsUsePublicCandidateOrderByScore() {
        when(songs.selectById(1L)).thenReturn(song(1, "artist", "rock"));
        when(redisTemplate.<String, String>opsForHash()).thenReturn(hashOperations);
        when(hashOperations.multiGet("recommend:itemcf:v1", List.of("1")))
                .thenReturn(List.of("""
                        [{"songId":2,"score":0.2},{"songId":3,"score":0.8},{"songId":4,"score":1.0}]
                        """));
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
        return results.stream().map(item -> item.getSong().getId()).toList();
    }
}
