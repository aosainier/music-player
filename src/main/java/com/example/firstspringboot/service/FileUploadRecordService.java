package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.entity.FileUploadRecord;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.FileUploadType;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.FileUploadRecordMapper;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.StorageService.StorageObjectStat;
import com.example.firstspringboot.vo.AudioVerifyVO;
import com.example.firstspringboot.vo.FileUploadVO;
import com.example.firstspringboot.vo.PresignUploadVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;

/**
 * 统一文件上传记录与归属校验服务：
 * - 签发时记录 UPLOADING 归属；
 * - 直传后校验存在性、实测大小、文件头魔数与可解析性，流转至 VERIFIED；
 * - 作品提交时锁定记录、校验归属与 ETag 版本、复制隔离至正式 songs/ 键，并原子流转至 BOUND。
 */
@Service
public class FileUploadRecordService {

    static final long MAX_AUDIO_BYTES = 50L * 1024 * 1024;
    private static final int HEAD_READ_BYTES = 64;
    static final String TEMP_AUDIO_PREFIX = "tmp/";
    private static final String FINAL_AUDIO_PREFIX = "songs/";

    private final FileUploadRecordMapper recordMapper;
    private final StorageService storageService;
    private final AudioIntegrityVerifier audioIntegrityVerifier;
    private final MinioProperties minioProperties;
    private final Clock clock;

    @Autowired
    public FileUploadRecordService(FileUploadRecordMapper recordMapper,
                                   StorageService storageService,
                                   AudioIntegrityVerifier audioIntegrityVerifier,
                                   MinioProperties minioProperties) {
        this(recordMapper, storageService, audioIntegrityVerifier, minioProperties, Clock.systemUTC());
    }

    FileUploadRecordService(FileUploadRecordMapper recordMapper,
                            StorageService storageService,
                            AudioIntegrityVerifier audioIntegrityVerifier,
                            MinioProperties minioProperties,
                            Clock clock) {
        this.recordMapper = recordMapper;
        this.storageService = storageService;
        this.audioIntegrityVerifier = audioIntegrityVerifier;
        this.minioProperties = minioProperties;
        this.clock = clock;
    }

    public void recordImageUpload(Long uploaderId,
                                  ImageCategory category,
                                  FileUploadVO uploaded,
                                  FileUploadStatus initialStatus,
                                  Long boundTargetId) {
        if (uploaderId == null || uploaded == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        FileUploadRecord record = new FileUploadRecord();
        record.setUploaderId(uploaderId);
        record.setBucket(uploaded.bucket());
        record.setObjectKey(uploaded.objectKey());
        record.setFileType(category == ImageCategory.AVATAR ? FileUploadType.AVATAR : FileUploadType.COVER);
        record.setContentType(uploaded.contentType());
        record.setDeclaredSize(uploaded.size());
        record.setActualSize(uploaded.size());
        record.setStatus(initialStatus != null ? initialStatus : FileUploadStatus.VERIFIED);
        record.setBoundTargetId(boundTargetId);
        record.setCreatedAt(now);
        record.setExpiresAt(now.plusHours(24));
        recordMapper.insert(record);
    }

    @Transactional
    public PresignUploadVO presignAudio(AudioPresignDTO request) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        PresignUploadVO presign = storageService.presignAudioUpload(request);

        LocalDateTime now = LocalDateTime.now(clock);
        long ttlSeconds = Math.max(presign.expiresInSeconds() + 1800L, 3600L);
        FileUploadRecord record = new FileUploadRecord();
        record.setUploaderId(userId);
        record.setBucket(presign.bucket());
        record.setObjectKey(presign.objectKey());
        record.setFileType(FileUploadType.AUDIO);
        record.setContentType(presign.contentType());
        record.setDeclaredSize(request.fileSize());
        record.setStatus(FileUploadStatus.UPLOADING);
        record.setCreatedAt(now);
        record.setExpiresAt(now.plusSeconds(ttlSeconds));
        if (recordMapper.insert(record) != 1) {
            throw new BusinessException("创建上传记录失败，请稍后重试");
        }
        return presign;
    }

    @Transactional
    public AudioVerifyVO verifyUploadedAudio(String rawObjectKey) {
        Long userId = LoginUserContext.requireLoginId("请先登录");
        String objectKey = normalizeKey(rawObjectKey);
        String bucket = minioProperties.getBuckets().getAudio();

        FileUploadRecord record = recordMapper.selectByBucketAndKeyForUpdate(bucket, objectKey);
        if (record == null) {
            throw new BusinessException("上传记录不存在，请先上传音频文件");
        }
        if (!userId.equals(record.getUploaderId())) {
            throw new AccessDeniedException("无权校验或引用他人的上传文件");
        }
        requireAudioRecord(record);
        if (record.getStatus() == FileUploadStatus.BOUND) {
            return new AudioVerifyVO(
                    record.getId(),
                    record.getBucket(),
                    record.getObjectKey(),
                    record.getActualSize() == null ? 0L : record.getActualSize(),
                    record.getObjectEtag(),
                    record.getStatus()
            );
        }

        requireUnexpired(record);
        StorageObjectStat stat = performObjectVerification(record);
        return new AudioVerifyVO(
                record.getId(),
                record.getBucket(),
                record.getObjectKey(),
                stat.size(),
                stat.etag(),
                FileUploadStatus.VERIFIED
        );
    }

    public BoundAudioResult prepareAudioForSongCreation(Long userId, String rawObjectKey) {
        String tempKey = normalizeKey(rawObjectKey);
        String bucket = minioProperties.getBuckets().getAudio();

        FileUploadRecord record = recordMapper.selectByBucketAndKeyForUpdate(bucket, tempKey);
        if (record == null) {
            throw new BusinessException("上传记录不存在，请先通过预签名接口上传音频");
        }
        if (!userId.equals(record.getUploaderId())) {
            throw new AccessDeniedException("无权引用他人上传的音频文件");
        }
        requireAudioRecord(record);
        if (record.getStatus() == FileUploadStatus.BOUND && record.getBoundTargetId() != null) {
            return new BoundAudioResult(true, record.getBoundTargetId(), record.getId(),
                    bucket, tempKey, record.getFinalObjectKey());
        }
        requireUnexpired(record);
        if (!tempKey.startsWith(TEMP_AUDIO_PREFIX)) {
            throw new BusinessException("音频上传路径无效，请重新上传");
        }

        if (record.getStatus() == FileUploadStatus.UPLOADING || record.getObjectEtag() == null
                || record.getObjectEtag().isBlank()) {
            performObjectVerification(record);
        } else {
            // 已校验记录在提交关联前再次核对对象版本，防止旧 PUT URL 覆盖内容。
            StorageObjectStat current = storageService.statObject(bucket, tempKey);
            if (current == null) {
                throw new BusinessException("音频对象不存在，请重新上传");
            }
            if (current.size() <= 0 || current.size() > MAX_AUDIO_BYTES) {
                throw new IllegalArgumentException("音频文件实际大小超出 50MB 限制");
            }
            if (!Objects.equals(record.getObjectEtag(), current.etag())) {
                throw new BusinessException("音频对象版本已变更，请重新校验后再提交");
            }
        }

        String finalKey = toFinalAudioKey(tempKey);
        storageService.copyObject(bucket, tempKey, bucket, finalKey, record.getObjectEtag());
        return new BoundAudioResult(false, null, record.getId(), bucket, tempKey, finalKey);
    }

    public void completeSongBind(BoundAudioResult prepared, Long songId) {
        if (prepared == null || prepared.alreadyBound() || songId == null) {
            return;
        }
        int updated = recordMapper.update(null, new LambdaUpdateWrapper<FileUploadRecord>()
                .eq(FileUploadRecord::getId, prepared.recordId())
                .eq(FileUploadRecord::getStatus, FileUploadStatus.VERIFIED)
                .set(FileUploadRecord::getStatus, FileUploadStatus.BOUND)
                .set(FileUploadRecord::getFinalObjectKey, prepared.finalKey())
                .set(FileUploadRecord::getBoundTargetId, songId));
        if (updated != 1) {
            throw new BusinessException("文件归属状态已变更，请刷新后重试");
        }
        // 清理由定时任务在事务提交且直传地址失效后执行，提交失败时原文件仍可重试。
    }

    private static void requireAudioRecord(FileUploadRecord record) {
        if (record.getFileType() != FileUploadType.AUDIO) {
            throw new IllegalArgumentException("仅允许校验和关联音频类型的上传文件");
        }
    }

    private void requireUnexpired(FileUploadRecord record) {
        if (record.getStatus() == FileUploadStatus.EXPIRED || record.getStatus() == FileUploadStatus.CLEANED
                || record.getExpiresAt() != null && !record.getExpiresAt().isAfter(LocalDateTime.now(clock))) {
            throw new BusinessException("上传文件已过期，请重新上传");
        }
        if (record.getStatus() != FileUploadStatus.UPLOADING && record.getStatus() != FileUploadStatus.VERIFIED) {
            throw new BusinessException("当前上传记录无法校验或关联");
        }
    }

    private StorageObjectStat performObjectVerification(FileUploadRecord record) {
        String bucket = record.getBucket();
        String objectKey = record.getObjectKey();
        String ext = extractExtension(objectKey);

        StorageObjectStat stat = storageService.statObject(bucket, objectKey);
        if (stat == null) {
            throw new BusinessException("音频对象不存在，请确认直传已完成");
        }
        if (stat.size() <= 0 || stat.size() > MAX_AUDIO_BYTES) {
            throw new IllegalArgumentException("音频文件实际大小超出 50MB 限制");
        }

        if (stat.etag() == null || stat.etag().isBlank()) {
            throw new BusinessException("音频对象缺少版本信息，请重新上传");
        }

        Path tempFile = null;
        try {
            tempFile = storageService.downloadToTempFile(bucket, objectKey, stat.etag());
            if (Files.size(tempFile) != stat.size()) {
                throw new BusinessException("音频文件大小已变化，请重新校验");
            }
            try (InputStream audio = Files.newInputStream(tempFile)) {
                audioIntegrityVerifier.validateHeader(audio.readNBytes(HEAD_READ_BYTES), ext);
            }
            audioIntegrityVerifier.validateParseable(tempFile, ext);
        } catch (IOException e) {
            throw new BusinessException("读取音频对象内容失败，请重新校验");
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                    /* 忽略临时文件清理异常 */
                }
            }
        }

        int updated = recordMapper.update(null, new LambdaUpdateWrapper<FileUploadRecord>()
                .eq(FileUploadRecord::getId, record.getId())
                .eq(FileUploadRecord::getStatus, record.getStatus())
                .set(FileUploadRecord::getStatus, FileUploadStatus.VERIFIED)
                .set(FileUploadRecord::getActualSize, stat.size())
                .set(FileUploadRecord::getObjectEtag, stat.etag()));
        if (updated != 1) {
            throw new BusinessException("文件校验状态已变更，请刷新后重试");
        }
        record.setStatus(FileUploadStatus.VERIFIED);
        record.setActualSize(stat.size());
        record.setObjectEtag(stat.etag());
        return stat;
    }

    private static String normalizeKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new IllegalArgumentException("音频对象键不能为空");
        }
        String key = rawKey.strip();
        if (key.startsWith("/") || key.contains("\\") || key.contains("..")
                || key.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("音频对象键格式不合法");
        }
        return key;
    }

    private static String extractExtension(String objectKey) {
        int dot = objectKey.lastIndexOf('.');
        int slash = objectKey.lastIndexOf('/');
        if (dot <= slash || dot == objectKey.length() - 1) {
            throw new IllegalArgumentException("音频仅支持 mp3、flac 或 wav 格式");
        }
        return objectKey.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    static String toFinalAudioKey(String tempKey) {
        return FINAL_AUDIO_PREFIX + tempKey.substring(TEMP_AUDIO_PREFIX.length());
    }

    public record BoundAudioResult(
            boolean alreadyBound,
            Long existingSongId,
            Long recordId,
            String bucket,
            String tempKey,
            String finalKey
    ) {
    }
}
