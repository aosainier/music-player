package com.example.firstspringboot.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.entity.FileUploadRecord;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.FileUploadType;
import com.example.firstspringboot.mapper.FileUploadRecordMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 定时清理过期上传和已绑定的临时副本。
 * 清理前重新加锁核对状态，删除失败将在后续调度重试。
 */
@Slf4j
@Service
public class FileUploadCleanupService {

    private static final int BATCH_LIMIT = 100;

    private final FileUploadRecordMapper recordMapper;
    private final StorageService storageService;
    private final Clock clock;

    @Autowired
    public FileUploadCleanupService(FileUploadRecordMapper recordMapper,
                                    StorageService storageService) {
        this(recordMapper, storageService, Clock.systemUTC());
    }

    FileUploadCleanupService(FileUploadRecordMapper recordMapper,
                             StorageService storageService,
                             Clock clock) {
        this.recordMapper = recordMapper;
        this.storageService = storageService;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${minio.cleanup-interval-ms:600000}")
    @Transactional
    public CleanupSummary cleanExpiredUploads() {
        LocalDateTime now = LocalDateTime.now(clock);
        int markedExpired = recordMapper.update(null, new LambdaUpdateWrapper<FileUploadRecord>()
                .eq(FileUploadRecord::getFileType, FileUploadType.AUDIO)
                .in(FileUploadRecord::getStatus, List.of(FileUploadStatus.UPLOADING, FileUploadStatus.VERIFIED))
                .le(FileUploadRecord::getExpiresAt, now)
                .set(FileUploadRecord::getStatus, FileUploadStatus.EXPIRED));

        List<FileUploadRecord> candidates = recordMapper.selectList(new LambdaQueryWrapper<FileUploadRecord>()
                .eq(FileUploadRecord::getFileType, FileUploadType.AUDIO)
                .and(query -> query.eq(FileUploadRecord::getStatus, FileUploadStatus.EXPIRED)
                        .or().eq(FileUploadRecord::getStatus, FileUploadStatus.BOUND)
                        .le(FileUploadRecord::getExpiresAt, now)
                        .isNull(FileUploadRecord::getTempCleanedAt)
                        .likeRight(FileUploadRecord::getObjectKey, FileUploadRecordService.TEMP_AUDIO_PREFIX))
                .orderByAsc(FileUploadRecord::getExpiresAt, FileUploadRecord::getId)
                .last("LIMIT " + BATCH_LIMIT));

        int cleaned = 0;
        int failed = 0;
        List<String> failureReasons = new ArrayList<>();

        for (FileUploadRecord candidate : candidates) {
            FileUploadRecord locked = recordMapper.selectByIdForUpdate(candidate.getId());
            if (locked == null || locked.getFileType() != FileUploadType.AUDIO) {
                continue;
            }
            boolean expired = locked.getStatus() == FileUploadStatus.EXPIRED;
            if (!expired && !canCleanBoundTemp(locked, now)) {
                continue;
            }
            try {
                storageService.deleteObject(locked.getBucket(), locked.getObjectKey());
                if (expired && isTemporaryKey(locked.getObjectKey())) {
                    // 固化成功后若作品事务回滚，还需回收未关联的正式副本。
                    storageService.deleteObject(locked.getBucket(),
                            FileUploadRecordService.toFinalAudioKey(locked.getObjectKey()));
                }
                LambdaUpdateWrapper<FileUploadRecord> cleanup = new LambdaUpdateWrapper<FileUploadRecord>()
                        .eq(FileUploadRecord::getId, locked.getId())
                        .eq(FileUploadRecord::getStatus, locked.getStatus())
                        .set(FileUploadRecord::getTempCleanedAt, now);
                if (expired) {
                    cleanup.set(FileUploadRecord::getStatus, FileUploadStatus.CLEANED);
                }
                if (recordMapper.update(null, cleanup) == 1) {
                    cleaned += 1;
                }
            } catch (RuntimeException e) {
                failed += 1;
                String reason = locked.getBucket() + "/" + locked.getObjectKey() + ": " + e.getMessage();
                failureReasons.add(reason);
                log.warn("清理过期临时上传对象失败，将在下次调度重试：{}", reason);
            }
        }

        if (markedExpired > 0 || cleaned > 0 || failed > 0) {
            log.info("临时上传清理完成：标记过期={}，清理成功={}，清理失败={}", markedExpired, cleaned, failed);
        }
        return new CleanupSummary(markedExpired, cleaned, failed, List.copyOf(failureReasons));
    }

    private static boolean canCleanBoundTemp(FileUploadRecord record, LocalDateTime now) {
        return record.getStatus() == FileUploadStatus.BOUND && record.getTempCleanedAt() == null
                && record.getExpiresAt() != null && !record.getExpiresAt().isAfter(now)
                && isTemporaryKey(record.getObjectKey()) && record.getFinalObjectKey() != null
                && !record.getObjectKey().equals(record.getFinalObjectKey());
    }

    private static boolean isTemporaryKey(String key) {
        return key != null && key.startsWith(FileUploadRecordService.TEMP_AUDIO_PREFIX);
    }

    public record CleanupSummary(int markedExpired, int cleaned, int failed, List<String> failureReasons) {
    }
}
