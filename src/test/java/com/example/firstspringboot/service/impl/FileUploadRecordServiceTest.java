package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.BoundAudioDTO;
import com.example.firstspringboot.service.FileUploadRecordService;
import com.example.firstspringboot.service.AudioIntegrityVerifier;
import com.example.firstspringboot.service.StorageService;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.entity.FileUploadRecord;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.FileUploadType;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.FileUploadRecordMapper;
import com.example.firstspringboot.dto.StorageObjectStatDTO;
import com.example.firstspringboot.vo.PresignUploadVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileUploadRecordServiceTest {

    private static final long CREATOR_ID = 42L;
    private static final long OTHER_ID = 99L;
    private static final Instant NOW = Instant.parse("2026-12-20T10:00:00Z");
    private static final String TEMP_KEY = "tmp/2026/12/track.mp3";
    private static final String FINAL_KEY = "songs/2026/12/track.mp3";

    @TempDir
    Path tempDir;

    @Mock
    private FileUploadRecordMapper recordMapper;
    @Mock
    private StorageService storageService;
    @Mock
    private AudioIntegrityVerifier verifier;

    private FileUploadRecordService service;

    @BeforeAll
    static void initMetadata() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), "file-upload-record-test"),
                FileUploadRecord.class);
    }

    @BeforeEach
    void setUp() {
        MinioProperties props = new MinioProperties();
        service = new FileUploadRecordServiceImpl(
                recordMapper, storageService, verifier, props, Clock.fixed(NOW, ZoneOffset.UTC));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                CREATOR_ID, null, List.of(new SimpleGrantedAuthority("ROLE_" + UserRole.CREATOR.name()))));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void presignCreatesUploadingRecordWithTempKey() {
        PresignUploadVO presign = new PresignUploadVO(
                "https://cdn/signed", "music-audio", TEMP_KEY, "PUT", "audio/mpeg",
                600, FileUploadRecordServiceImpl.MAX_AUDIO_BYTES, "https://cdn/" + TEMP_KEY);
        when(storageService.presignAudioUpload(any())).thenReturn(presign);
        when(recordMapper.insert(any(FileUploadRecord.class))).thenReturn(1);

        var result = service.presignAudio(new AudioPresignDTO("track.mp3", 1024L, "audio/mpeg"));

        assertThat(result.getObjectKey()).isEqualTo(TEMP_KEY);
        ArgumentCaptor<FileUploadRecord> captor = ArgumentCaptor.forClass(FileUploadRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertThat(captor.getValue().getUploaderId()).isEqualTo(CREATOR_ID);
        assertThat(captor.getValue().getStatus()).isEqualTo(FileUploadStatus.UPLOADING);
        assertThat(captor.getValue().getFileType()).isEqualTo(FileUploadType.AUDIO);
        assertThat(captor.getValue().getDeclaredSize()).isEqualTo(1024L);
    }

    @Test
    void verifyUploadedAudioChecksStatHeaderAndParseabilityThenMarksVerified() throws Exception {
        FileUploadRecord record = record(CREATOR_ID, FileUploadStatus.UPLOADING, null);
        Path downloaded = Files.write(tempDir.resolve("audio.mp3"), new byte[]{'I', 'D', '3', 3});
        when(recordMapper.selectByBucketAndKeyForUpdate("music-audio", TEMP_KEY)).thenReturn(record);
        when(storageService.statObject("music-audio", TEMP_KEY))
                .thenReturn(new StorageObjectStatDTO(4L, "etag-1", "audio/mpeg"));
        when(storageService.downloadToTempFile("music-audio", TEMP_KEY, "etag-1")).thenReturn(downloaded);
        when(recordMapper.update(isNull(), any())).thenReturn(1);

        var verified = service.verifyUploadedAudio(TEMP_KEY);

        assertThat(verified.getStatus()).isEqualTo(FileUploadStatus.VERIFIED);
        assertThat(verified.getActualSize()).isEqualTo(4L);
        assertThat(verified.getEtag()).isEqualTo("etag-1");
        verify(verifier).validateHeader(any(), eq("mp3"));
        verify(verifier).validateParseable(downloaded, "mp3");
        assertThat(Files.exists(downloaded)).isFalse();
    }

    @Test
    void verifyRejectsMissingOversizedDisguisedAndForeignFiles() throws Exception {
        // 他人文件
        when(recordMapper.selectByBucketAndKeyForUpdate("music-audio", TEMP_KEY))
                .thenReturn(record(OTHER_ID, FileUploadStatus.UPLOADING, null));
        assertThatThrownBy(() -> service.verifyUploadedAudio(TEMP_KEY))
                .isInstanceOf(AccessDeniedException.class);

        // 对象缺失
        when(recordMapper.selectByBucketAndKeyForUpdate("music-audio", TEMP_KEY))
                .thenReturn(record(CREATOR_ID, FileUploadStatus.UPLOADING, null));
        when(storageService.statObject("music-audio", TEMP_KEY)).thenReturn(null);
        assertThatThrownBy(() -> service.verifyUploadedAudio(TEMP_KEY))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");

        // 实测超限
        when(storageService.statObject("music-audio", TEMP_KEY))
                .thenReturn(new StorageObjectStatDTO(FileUploadRecordServiceImpl.MAX_AUDIO_BYTES + 1, "e", "audio/mpeg"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.verifyUploadedAudio(TEMP_KEY))
                .withMessageContaining("50MB");

        // 伪装文件头
        Path downloaded = Files.write(tempDir.resolve("disguised.mp3"), new byte[]{'x'});
        when(storageService.statObject("music-audio", TEMP_KEY))
                .thenReturn(new StorageObjectStatDTO(1L, "e", "audio/mpeg"));
        when(storageService.downloadToTempFile("music-audio", TEMP_KEY, "e")).thenReturn(downloaded);
        doThrow(new IllegalArgumentException("音频文件头与格式不匹配"))
                .when(verifier).validateHeader(any(), eq("mp3"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.verifyUploadedAudio(TEMP_KEY))
                .withMessageContaining("不匹配");
    }

    @Test
    void prepareAudioDetectsTamperingHandlesIdempotencyAndCopiesToFinalKey() {
        // ETag 被改写
        FileUploadRecord verified = record(CREATOR_ID, FileUploadStatus.VERIFIED, "etag-original");
        when(recordMapper.selectByBucketAndKeyForUpdate("music-audio", TEMP_KEY)).thenReturn(verified);
        when(storageService.statObject("music-audio", TEMP_KEY))
                .thenReturn(new StorageObjectStatDTO(1024L, "etag-tampered", "audio/mpeg"));
        assertThatThrownBy(() -> service.prepareAudioForSongCreation(CREATOR_ID, TEMP_KEY))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("版本已变更");
        verify(storageService, never()).copyObject(any(), any(), any(), any(), any());

        // 正常固化复制到 songs/
        when(storageService.statObject("music-audio", TEMP_KEY))
                .thenReturn(new StorageObjectStatDTO(1024L, "etag-original", "audio/mpeg"));
        var prepared = service.prepareAudioForSongCreation(CREATOR_ID, TEMP_KEY);
        assertThat(prepared.isAlreadyBound()).isFalse();
        assertThat(prepared.getFinalKey()).isEqualTo(FINAL_KEY);
        verify(storageService).copyObject("music-audio", TEMP_KEY, "music-audio", FINAL_KEY, "etag-original");

        // 重复提交幂等返回原歌曲 ID
        FileUploadRecord bound = record(CREATOR_ID, FileUploadStatus.BOUND, "etag-original");
        bound.setBoundTargetId(777L);
        bound.setFinalObjectKey(FINAL_KEY);
        when(recordMapper.selectByBucketAndKeyForUpdate("music-audio", TEMP_KEY)).thenReturn(bound);
        var dup = service.prepareAudioForSongCreation(CREATOR_ID, TEMP_KEY);
        assertThat(dup.isAlreadyBound()).isTrue();
        assertThat(dup.getExistingSongId()).isEqualTo(777L);
    }

    @Test
    void reverifiesChangedSnapshotAndPersistsItsEtag() throws Exception {
        FileUploadRecord record = record(CREATOR_ID, FileUploadStatus.VERIFIED, "previous");
        Path downloaded = Files.write(tempDir.resolve("audio.mp3"), new byte[]{'I', 'D', '3'});
        when(recordMapper.selectByBucketAndKeyForUpdate("music-audio", TEMP_KEY)).thenReturn(record);
        when(storageService.statObject("music-audio", TEMP_KEY))
                .thenReturn(new StorageObjectStatDTO(3L, "replacement", "audio/mpeg"));
        when(storageService.downloadToTempFile("music-audio", TEMP_KEY, "replacement")).thenReturn(downloaded);
        when(recordMapper.update(isNull(), any())).thenReturn(1);

        assertThat(service.verifyUploadedAudio(TEMP_KEY).getEtag()).isEqualTo("replacement");
        assertThat(record.getObjectEtag()).isEqualTo("replacement");
        verify(recordMapper).update(isNull(), any());
    }

    @Test
    void expiredRecordIsRejectedBeforeReadingStorage() {
        FileUploadRecord record = record(CREATOR_ID, FileUploadStatus.VERIFIED, "previous");
        record.setExpiresAt(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC));
        when(recordMapper.selectByBucketAndKeyForUpdate("music-audio", TEMP_KEY)).thenReturn(record);

        assertThatThrownBy(() -> service.verifyUploadedAudio(TEMP_KEY))
                .isInstanceOf(BusinessException.class).hasMessageContaining("过期");
        verify(storageService, never()).statObject(any(), any());
    }

    @Test
    void bindingLeavesTemporaryObjectAvailableUntilCommittedCleanup() {
        var prepared = new BoundAudioDTO(
                false, null, 1L, "music-audio", TEMP_KEY, FINAL_KEY);
        when(recordMapper.update(isNull(), any())).thenReturn(1);

        service.completeSongBind(prepared, 777L);

        verify(storageService, never()).deleteObject(any(), any());
    }

    private static FileUploadRecord record(Long uploaderId, FileUploadStatus status, String etag) {
        FileUploadRecord r = new FileUploadRecord();
        r.setId(1L);
        r.setUploaderId(uploaderId);
        r.setBucket("music-audio");
        r.setObjectKey(TEMP_KEY);
        r.setFileType(FileUploadType.AUDIO);
        r.setContentType("audio/mpeg");
        r.setDeclaredSize(1024L);
        r.setStatus(status);
        r.setObjectEtag(etag);
        r.setExpiresAt(LocalDateTime.ofInstant(NOW, ZoneOffset.UTC).plusHours(1));
        return r;
    }
}
