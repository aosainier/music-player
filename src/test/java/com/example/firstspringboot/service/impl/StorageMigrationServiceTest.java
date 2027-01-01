package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.MigrationOptionsDTO;
import com.example.firstspringboot.service.StorageMigrationService;
import com.example.firstspringboot.service.StorageService;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.mapper.SongMapper;
import com.example.firstspringboot.mapper.UserMapper;
import com.example.firstspringboot.dto.StorageObjectStatDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StorageMigrationServiceTest {

    @TempDir
    Path tempDir;

    @BeforeAll
    static void initMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "storage-migration-test");
        TableInfoHelper.initTableInfo(assistant, User.class);
        TableInfoHelper.initTableInfo(assistant, Song.class);
    }

    @Test
    void migratesLegacyAssetsVerifiesContentWritesManifestAndRollsBack() throws Exception {
        Path avatarFile = tempDir.resolve("avatar/u1.png");
        Path coverFile = tempDir.resolve("cover/c1.jpg");
        Path audioFile = tempDir.resolve("music/s1.mp3");
        Files.createDirectories(avatarFile.getParent());
        Files.createDirectories(coverFile.getParent());
        Files.createDirectories(audioFile.getParent());
        Files.writeString(avatarFile, "avatar-bytes");
        Files.writeString(coverFile, "cover-bytes");
        Files.writeString(audioFile, "audio-bytes");

        UserMapper userMapper = mock(UserMapper.class);
        SongMapper songMapper = mock(SongMapper.class);

        User user = new User();
        user.setId(1L);
        user.setAvatar("/uploads/avatar/u1.png");

        Song coverSong = new Song();
        coverSong.setId(10L);
        coverSong.setCover("/uploads/cover/c1.jpg");

        Song audioSong = new Song();
        audioSong.setId(10L);
        audioSong.setUrl("/uploads/music/s1.mp3");

        when(userMapper.selectList(any())).thenReturn(List.of(user));
        when(songMapper.selectList(any())).thenReturn(List.of(coverSong), List.of(audioSong));

        Map<String, byte[]> fakeObjects = new HashMap<>();
        StorageService fakeStorage = mock(StorageService.class);
        org.mockito.Mockito.doAnswer(inv -> {
            String key = inv.getArgument(0) + "/" + inv.getArgument(1);
            Path local = inv.getArgument(2);
            fakeObjects.put(key, Files.readAllBytes(local));
            return null;
        }).when(fakeStorage).putLocalFile(any(), any(), any(), any());
        when(fakeStorage.statObject(any(), any())).thenAnswer(inv -> {
            byte[] data = fakeObjects.get(inv.getArgument(0) + "/" + inv.getArgument(1));
            return data == null ? null : new StorageObjectStatDTO(data.length, "etag", "application/octet-stream");
        });
        when(fakeStorage.downloadToTempFile(any(), any())).thenAnswer(inv -> {
            byte[] data = fakeObjects.get(inv.getArgument(0) + "/" + inv.getArgument(1));
            if (data == null) throw new IOException("missing");
            Path p = Files.createTempFile(tempDir, "dl-", ".bin");
            Files.write(p, data);
            return p;
        });
        when(fakeStorage.buildPublicUrl(any(), any()))
                .thenAnswer(inv -> "http://localhost:9000/" + inv.getArgument(0) + "/" + inv.getArgument(1));

        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        StorageMigrationService migrationService = new StorageMigrationServiceImpl(
                userMapper, songMapper, fakeStorage, new MinioProperties(), objectMapper);

        Path manifestPath = tempDir.resolve("manifest/rollback.json");
        when(userMapper.update(isNull(), any())).thenAnswer(invocation -> {
            assertThat(objectMapper.readTree(manifestPath.toFile()).size()).isEqualTo(3);
            return 1;
        });
        when(songMapper.update(isNull(), any())).thenReturn(1, 0, 1, 0);
        var report = migrationService.migrateLegacyAssets(new MigrationOptionsDTO(tempDir, 2, manifestPath));

        assertThat(report.getAvatarsMigrated()).isEqualTo(1);
        assertThat(report.getCoversMigrated()).isEqualTo(1);
        assertThat(report.getAudiosMigrated()).isZero();
        assertThat(report.getTotalManifestEntries()).isEqualTo(3);
        assertThat(report.getErrors()).singleElement().asString().contains("引用已变化");
        assertThat(Files.exists(manifestPath)).isTrue();

        var rollback = migrationService.rollback(manifestPath);
        assertThat(rollback.getTotalEntries()).isEqualTo(3);
        assertThat(rollback.getRestored()).isEqualTo(2);
        assertThat(rollback.getSkipped()).isEqualTo(1);
        assertThat(rollback.getErrors()).isEmpty();
        verify(userMapper, times(2)).update(isNull(), any());
        verify(songMapper, times(4)).update(isNull(), any());

        Path badManifestPath = Files.writeString(tempDir.resolve("file-parent"), "existing data")
                .resolve("rollback.json");
        assertThatThrownBy(() -> migrationService.migrateLegacyAssets(
                new MigrationOptionsDTO(tempDir, 2, badManifestPath))).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> migrationService.migrateLegacyAssets(
                new MigrationOptionsDTO(tempDir, 2, manifestPath))).isInstanceOf(IOException.class)
                .hasMessageContaining("回滚清单已存在");
        verify(userMapper, times(2)).update(isNull(), any());
        verify(songMapper, times(4)).update(isNull(), any());
    }
}
