package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.StorageService;
import com.example.firstspringboot.vo.SongPlayUrlVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SongPlayUrlServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-20T10:00:00Z");

    @Mock
    private SongMapper songMapper;
    @Mock
    private StorageService storageService;
    @Mock
    private ObjectProvider<StorageService> storageServiceProvider;

    private SongServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SongServiceImpl();
        MinioProperties minioProps = new MinioProperties();
        minioProps.setPlayUrlExpireSeconds(900);
        ReflectionTestUtils.setField(service, "songMapper", songMapper);
        ReflectionTestUtils.setField(service, "storageServiceProvider", storageServiceProvider);
        ReflectionTestUtils.setField(service, "minioProperties", minioProps);
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
    }

    @Test
    void issuesFifteenMinutePresignedGetUrlForPublicMinioSong() {
        Song song = buildSong(10L, "minio://music-audio/2026/12/track.mp3",
                SongAuditStatus.APPROVED, SongPublishStatus.ONLINE);
        when(songMapper.selectById(10L)).thenReturn(song);
        when(storageServiceProvider.getIfAvailable()).thenReturn(storageService);
        when(storageService.presignAudioRead("music-audio", "2026/12/track.mp3", 900))
                .thenReturn("https://cdn.example.com/music-audio/2026/12/track.mp3?X-Amz-Signature=abc");

        SongPlayUrlVO result = service.getPlayUrl(10L);

        assertThat(result.getSongId()).isEqualTo(10L);
        assertThat(result.getUrl()).isEqualTo("https://cdn.example.com/music-audio/2026/12/track.mp3?X-Amz-Signature=abc");
        assertThat(result.isTemporary()).isTrue();
        assertThat(result.getExpiresInSeconds()).isEqualTo(900);
        assertThat(result.getExpiresAt()).isEqualTo(FIXED_NOW.plusSeconds(900));
        verify(storageService).presignAudioRead("music-audio", "2026/12/track.mp3", 900);
    }

    @Test
    void returnsLocalPathDirectlyWithoutExpiryForLegacySong() {
        Song song = buildSong(1L, "/uploads/music/test.mp3",
                SongAuditStatus.APPROVED, SongPublishStatus.ONLINE);
        when(songMapper.selectById(1L)).thenReturn(song);

        SongPlayUrlVO result = service.getPlayUrl(1L);

        assertThat(result.getSongId()).isEqualTo(1L);
        assertThat(result.getUrl()).isEqualTo("/uploads/music/test.mp3");
        assertThat(result.isTemporary()).isFalse();
        assertThat(result.getExpiresAt()).isNull();
        assertThat(result.getExpiresInSeconds()).isNull();
    }

    @ParameterizedTest
    @CsvSource({
            "PENDING, ONLINE",
            "PENDING, OFFLINE",
            "REJECTED, OFFLINE",
            "APPROVED, OFFLINE"
    })
    void rejectsNonPublicSongs(SongAuditStatus audit, SongPublishStatus publish) {
        when(songMapper.selectById(20L))
                .thenReturn(buildSong(20L, "/uploads/music/test.mp3", audit, publish));

        assertThatThrownBy(() -> service.getPlayUrl(20L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("暂不可播放");
    }

    @Test
    void rejectsBannedSongEvenIfApprovedAndOnline() {
        Song banned = buildSong(25L, "/uploads/music/test.mp3", SongAuditStatus.APPROVED, SongPublishStatus.ONLINE);
        banned.setModerationStatus(SongModerationStatus.BANNED);
        when(songMapper.selectById(25L)).thenReturn(banned);

        assertThatThrownBy(() -> service.getPlayUrl(25L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("暂不可播放");
    }

    @Test
    void rejectsInvalidIdMissingSongAndMalformedMinioUri() {
        assertThatIllegalArgumentException().isThrownBy(() -> service.getPlayUrl(0L));
        assertThatIllegalArgumentException().isThrownBy(() -> service.getPlayUrl(null));

        when(songMapper.selectById(99L)).thenReturn(null);
        assertThatThrownBy(() -> service.getPlayUrl(99L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");

        when(songMapper.selectById(30L)).thenReturn(buildSong(30L, "minio://music-audio/../secret.mp3",
                SongAuditStatus.APPROVED, SongPublishStatus.ONLINE));
        assertThatThrownBy(() -> service.getPlayUrl(30L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无效");

        when(songMapper.selectById(31L)).thenReturn(buildSong(31L, "minio://broken-only-bucket",
                SongAuditStatus.APPROVED, SongPublishStatus.ONLINE));
        assertThatThrownBy(() -> service.getPlayUrl(31L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("无效");
    }

    private static Song buildSong(Long id, String url, SongAuditStatus audit, SongPublishStatus publish) {
        Song song = new Song();
        song.setId(id);
        song.setName("Test " + id);
        song.setUrl(url);
        song.setAuditStatus(audit);
        song.setPublishStatus(publish);
        return song;
    }
}
