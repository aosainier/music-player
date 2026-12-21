package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.entity.FileUploadRecord;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.FileUploadType;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.FileUploadRecordMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileUploadCleanupServiceTest {

    @Mock
    private FileUploadRecordMapper recordMapper;
    @Mock
    private StorageService storageService;

    private FileUploadCleanupService service;

    @BeforeAll
    static void initMetadata() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), "file-cleanup-test"),
                FileUploadRecord.class);
    }

    @BeforeEach
    void setUp() {
        service = new FileUploadCleanupService(
                recordMapper, storageService, Clock.fixed(Instant.parse("2026-12-20T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void cleansExpiredSkipsConcurrentlyBoundAndRetriesFailedDeletes() {
        FileUploadRecord ok = record(1L, "tmp/a.mp3", FileUploadStatus.EXPIRED);
        FileUploadRecord raced = record(2L, "tmp/b.mp3", FileUploadStatus.EXPIRED);
        FileUploadRecord racedBound = record(2L, "tmp/b.mp3", FileUploadStatus.BOUND);
        FileUploadRecord failing = record(3L, "tmp/c.mp3", FileUploadStatus.EXPIRED);

        when(recordMapper.update(isNull(), any())).thenReturn(2, 1);
        when(recordMapper.selectList(any())).thenReturn(List.of(ok, raced, failing));
        when(recordMapper.selectByIdForUpdate(1L)).thenReturn(ok);
        when(recordMapper.selectByIdForUpdate(2L)).thenReturn(racedBound);
        when(recordMapper.selectByIdForUpdate(3L)).thenReturn(failing);
        doNothing().when(storageService).deleteObject("music-audio", "tmp/a.mp3");
        doNothing().when(storageService).deleteObject("music-audio", "songs/a.mp3");
        doThrow(new BusinessException("minio timeout"))
                .when(storageService).deleteObject("music-audio", "tmp/c.mp3");

        var summary = service.cleanExpiredUploads();

        assertThat(summary.markedExpired()).isEqualTo(2);
        assertThat(summary.cleaned()).isEqualTo(1);
        assertThat(summary.failed()).isEqualTo(1);
        assertThat(summary.failureReasons()).hasSize(1);
        assertThat(summary.failureReasons().get(0)).contains("tmp/c.mp3");

        verify(storageService).deleteObject("music-audio", "tmp/a.mp3");
        verify(storageService).deleteObject("music-audio", "songs/a.mp3");
        verify(storageService, never()).deleteObject("music-audio", "tmp/b.mp3");
        verify(storageService).deleteObject("music-audio", "tmp/c.mp3");
    }

    @Test
    void retriesExpiredBoundTemporaryCopyButPreservesTheSongObject() {
        FileUploadRecord bound = record(7L, "tmp/song.mp3", FileUploadStatus.BOUND);
        bound.setFinalObjectKey("songs/song.mp3");
        bound.setExpiresAt(LocalDateTime.parse("2026-12-20T11:59:59"));
        when(recordMapper.update(isNull(), any())).thenReturn(0, 0, 1);
        when(recordMapper.selectList(any())).thenReturn(List.of(bound));
        when(recordMapper.selectByIdForUpdate(7L)).thenReturn(bound);
        doThrow(new BusinessException("minio timeout")).doNothing()
                .when(storageService).deleteObject("music-audio", "tmp/song.mp3");

        assertThat(service.cleanExpiredUploads().failed()).isEqualTo(1);
        assertThat(service.cleanExpiredUploads().cleaned()).isEqualTo(1);
        verify(storageService, never()).deleteObject("music-audio", "songs/song.mp3");
    }

    private static FileUploadRecord record(Long id, String key, FileUploadStatus status) {
        FileUploadRecord r = new FileUploadRecord();
        r.setId(id);
        r.setBucket("music-audio");
        r.setObjectKey(key);
        r.setFileType(FileUploadType.AUDIO);
        r.setStatus(status);
        return r;
    }
}
