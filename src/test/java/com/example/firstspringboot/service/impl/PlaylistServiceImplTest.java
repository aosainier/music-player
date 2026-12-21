package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.entity.Playlist;
import com.example.firstspringboot.entity.PlaylistSong;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.mapper.PlaylistMapper;
import com.example.firstspringboot.mapper.PlaylistSongMapper;
import com.example.firstspringboot.mapper.SongMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlaylistServiceImplTest {

    @Mock
    private PlaylistMapper playlistMapper;
    @Mock
    private PlaylistSongMapper playlistSongMapper;
    @Mock
    private SongMapper songMapper;

    private PlaylistServiceImpl service;

    @BeforeAll
    static void initMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "playlist-vis-test");
        TableInfoHelper.initTableInfo(assistant, Playlist.class);
        TableInfoHelper.initTableInfo(assistant, PlaylistSong.class);
        TableInfoHelper.initTableInfo(assistant, Song.class);
    }

    @BeforeEach
    void setUp() {
        service = new PlaylistServiceImpl();
        ReflectionTestUtils.setField(service, "playlistMapper", playlistMapper);
        ReflectionTestUtils.setField(service, "playlistSongMapper", playlistSongMapper);
        ReflectionTestUtils.setField(service, "songMapper", songMapper);
    }

    @Test
    void detailAndListHideOfflineBannedAndPendingSongs() {
        Playlist playlist = new Playlist();
        playlist.setId(1L);
        playlist.setName("精选歌单");

        PlaylistSong r1 = rel(1L, 10L);
        PlaylistSong r2 = rel(1L, 11L);
        PlaylistSong r3 = rel(1L, 12L);
        PlaylistSong r4 = rel(1L, 13L);

        Song ok = song(10L, SongAuditStatus.APPROVED, SongPublishStatus.ONLINE, SongModerationStatus.NORMAL);
        Song offline = song(11L, SongAuditStatus.APPROVED, SongPublishStatus.OFFLINE, SongModerationStatus.NORMAL);
        Song banned = song(12L, SongAuditStatus.APPROVED, SongPublishStatus.ONLINE, SongModerationStatus.BANNED);
        Song pending = song(13L, SongAuditStatus.PENDING, SongPublishStatus.ONLINE, SongModerationStatus.NORMAL);

        when(playlistMapper.selectById(1L)).thenReturn(playlist);
        when(playlistSongMapper.selectList(any())).thenReturn(List.of(r1, r2, r3, r4));
        when(songMapper.selectBatchIds(List.of(10L, 11L, 12L, 13L))).thenReturn(List.of(ok, offline, banned, pending));

        var detail = service.detail(1L);
        assertThat(detail.getSongs()).extracting(vo -> vo.getId()).containsExactly(10L);

        when(playlistMapper.selectList(any())).thenReturn(List.of(playlist));
        when(songMapper.selectCount(any())).thenReturn(1L);
        var list = service.list();
        assertThat(list).singleElement().satisfies(vo -> assertThat(vo.getSongCount()).isEqualTo(1L));
    }

    private static PlaylistSong rel(Long playlistId, Long songId) {
        PlaylistSong r = new PlaylistSong();
        r.setPlaylistId(playlistId);
        r.setSongId(songId);
        return r;
    }

    private static Song song(Long id, SongAuditStatus audit, SongPublishStatus publish, SongModerationStatus moderation) {
        Song s = new Song();
        s.setId(id);
        s.setName("Song " + id);
        s.setAuditStatus(audit);
        s.setPublishStatus(publish);
        s.setModerationStatus(moderation);
        return s;
    }
}
