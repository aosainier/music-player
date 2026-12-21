package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.config.LyricProperties;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.service.LyricAudioService.AudioVersion;
import com.example.firstspringboot.service.LyricAudioService.LocalAudio;
import com.example.firstspringboot.service.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LyricAudioServiceMinioTest {

    @TempDir
    Path tempDir;

    private SongMapper songMapper;
    private StorageService storageService;
    private LyricAudioServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        songMapper = mock(SongMapper.class);
        storageService = mock(StorageService.class);
        ObjectProvider<StorageService> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(storageService);

        LyricProperties props = new LyricProperties();
        props.setMusicDir(tempDir.toString());

        service = new LyricAudioServiceImpl();
        ReflectionTestUtils.setField(service, "songMapper", songMapper);
        ReflectionTestUtils.setField(service, "props", props);
        ReflectionTestUtils.setField(service, "storageServiceProvider", provider);
    }

    @Test
    void resolvesMinioAudioVersionMaterializesTempFileAndDeletesOnClose() throws Exception {
        Song song = new Song();
        song.setId(50L);
        song.setUrl("minio://music-audio/2026/12/sample.mp3");
        when(songMapper.selectById(50L)).thenReturn(song);

        Path downloaded = Files.writeString(tempDir.resolve("downloaded.mp3"), "audio-bytes");
        when(storageService.downloadToTempFile("music-audio", "2026/12/sample.mp3")).thenReturn(downloaded);

        AudioVersion resolved = service.resolve(50L);
        assertThat(resolved).isNotNull();
        assertThat(resolved.path()).isNull();
        assertThat(resolved.version()).hasSize(64);
        assertThat(service.readSidecarLrc(resolved)).isEmpty();

        try (LocalAudio local = service.materialize(50L, resolved)) {
            assertThat(local.temporary()).isTrue();
            assertThat(local.path()).isEqualTo(downloaded);
            assertThat(Files.exists(downloaded)).isTrue();
        }
        assertThat(Files.exists(downloaded)).isFalse();
    }

    @Test
    void localAudioMaterializeDoesNotDeleteOriginalFile() throws Exception {
        Path localFile = Files.writeString(tempDir.resolve("test.mp3"), "local-audio");
        Song song = new Song();
        song.setId(51L);
        song.setUrl("/uploads/music/test.mp3");
        when(songMapper.selectById(51L)).thenReturn(song);

        AudioVersion resolved = service.resolve(51L);
        assertThat(resolved).isNotNull();
        assertThat(resolved.path()).isNotNull();

        try (LocalAudio local = service.materialize(51L, resolved)) {
            assertThat(local.temporary()).isFalse();
            assertThat(local.path()).isEqualTo(resolved.path());
        }
        assertThat(Files.exists(localFile)).isTrue();
    }
}
