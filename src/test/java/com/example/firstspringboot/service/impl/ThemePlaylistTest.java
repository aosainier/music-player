package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.dto.UserThemePlaylistCreateDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.UserThemePlaylist;
import com.example.firstspringboot.entity.UserThemePlaylistSong;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserThemePlaylistMapper;
import com.example.firstspringboot.mapper.UserThemePlaylistSongMapper;
import com.example.firstspringboot.vo.SongVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ThemePlaylistTest {

    @Mock
    private UserThemePlaylistMapper playlists;
    @Mock
    private UserThemePlaylistSongMapper relations;
    @Mock
    private SongMapper songs;

    @InjectMocks
    private PlaylistServiceImpl service;

    @BeforeAll
    static void initMetadata() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "theme-playlist-test");
        TableInfoHelper.initTableInfo(assistant, Song.class);
        TableInfoHelper.initTableInfo(assistant, UserThemePlaylist.class);
        TableInfoHelper.initTableInfo(assistant, UserThemePlaylistSong.class);
    }

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("7", null, List.of()));
    }

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void savesForCurrentUserAndPreservesDistinctOrder() {
        when(songs.selectList(any())).thenReturn(List.of(publicSong(2), publicSong(3)));
        when(playlists.insert(any(UserThemePlaylist.class))).thenAnswer(call -> {
            UserThemePlaylist playlist = call.getArgument(0);
            assertEquals(7L, playlist.getUserId());
            playlist.setId(99L);
            return 1;
        });
        var result = service.createThemePlaylist(new UserThemePlaylistCreateDTO(" 安静夜晚 ", "晚间散步", List.of(3L, 2L, 3L)));
        assertEquals(99L, result.getId());
        assertEquals("安静夜晚", result.getTitle());
        assertEquals(List.of(3L, 2L), result.getSongs().stream().map(SongVO::getId).toList());
        ArgumentCaptor<UserThemePlaylistSong> saved = ArgumentCaptor.forClass(UserThemePlaylistSong.class);
        verify(relations, times(2)).insert(saved.capture());
        assertEquals(List.of(3L, 2L), saved.getAllValues().stream().map(UserThemePlaylistSong::getSongId).toList());
        assertEquals(List.of(0, 1), saved.getAllValues().stream().map(UserThemePlaylistSong::getSort).toList());
    }

    @Test
    void refusesToSaveWhenAnySongWasTakenOffline() {
        Song hidden = publicSong(2);
        hidden.setPublishStatus(SongPublishStatus.OFFLINE);
        when(songs.selectList(any())).thenReturn(List.of(publicSong(1), hidden));
        assertThrows(BusinessException.class, () -> service.createThemePlaylist(
                new UserThemePlaylistCreateDTO("标题", "散步", List.of(1L, 2L))));
        verifyNoInteractions(playlists, relations);
    }

    @Test
    void detailScopesLookupToOwnerBeforeReadingSongs() {
        when(playlists.selectOne(any())).thenAnswer(call -> {
            LambdaQueryWrapper<?> lookup = call.getArgument(0);
            assertTrue(lookup.getSqlSegment().contains("user_id"));
            assertTrue(lookup.getSqlSegment().contains("id"));
            assertTrue(lookup.getParamNameValuePairs().containsValue(7L));
            assertTrue(lookup.getParamNameValuePairs().containsValue(99L));
            return null;
        });
        assertThrows(BusinessException.class, () -> service.themePlaylistDetail(99L));
        verifyNoInteractions(relations, songs);
    }

    @Test
    void detailFiltersHiddenSongsAndKeepsOriginalOrder() {
        UserThemePlaylist playlist = new UserThemePlaylist();
        playlist.setId(99L);
        playlist.setUserId(7L);
        playlist.setTitle("主题歌单");
        when(playlists.selectOne(any())).thenReturn(playlist);
        when(relations.selectList(any())).thenReturn(List.of(relation(3), relation(1), relation(2)));
        Song hidden = publicSong(1);
        hidden.setPublishStatus(SongPublishStatus.OFFLINE);
        when(songs.selectList(any())).thenReturn(List.of(publicSong(2), hidden, publicSong(3)));
        var result = service.themePlaylistDetail(99L);
        assertEquals(2, result.getSongCount());
        assertEquals(List.of(3L, 2L), result.getSongs().stream().map(SongVO::getId).toList());
    }

    @Test
    void listReadsOnlyCurrentUserAndAnonymousRequestsAreRefused() {
        when(playlists.listOwned(7L)).thenReturn(List.of());
        assertTrue(service.listThemePlaylists().isEmpty());
        verify(playlists).listOwned(7L);
        SecurityContextHolder.clearContext();
        assertThrows(UnauthorizedException.class, service::listThemePlaylists);
    }

    private static UserThemePlaylistSong relation(long songId) {
        var relation = new UserThemePlaylistSong();
        relation.setSongId(songId);
        return relation;
    }

    private static Song publicSong(long id) {
        var song = new Song();
        song.setId(id);
        song.setAuditStatus(SongAuditStatus.APPROVED);
        song.setPublishStatus(SongPublishStatus.ONLINE);
        return song;
    }
}
