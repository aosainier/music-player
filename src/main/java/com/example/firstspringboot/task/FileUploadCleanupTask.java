package com.example.firstspringboot.task;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.example.firstspringboot.entity.FileUploadRecord;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.FileUploadType;
import com.example.firstspringboot.mapper.FileUploadRecordMapper;
import com.example.firstspringboot.service.StorageService;
import com.example.firstspringboot.utils.StorageFileUtil;
import jakarta.annotation.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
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
@Component
@NoArgsConstructor
@AllArgsConstructor
public class FileUploadCleanupTask {

    private static final int BATCH_LIMIT = 100;

    @Resource
    private FileUploadRecordMapper fileUploadRecordMapper;

    @Resource
    private StorageService storageService;

    private Clock clock = Clock.systemUTC();

    @Scheduled(fixedDelayString = "${minio.cleanup-interval-ms:600000}")
    @Transactional
    public CleanupResult cleanExpiredUploads() {
        LocalDateTime now = LocalDateTime.now(clock);
        int markedExpired = fileUploadRecordMapper.update(null, new LambdaUpdateWrapper<FileUploadRecord>()
                .eq(FileUploadRecord::getFileType, FileUploadType.AUDIO)
                .in(FileUploadRecord::getStatus, List.of(FileUploadStatus.UPLOADING, FileUploadStatus.VERIFIED))
                .le(FileUploadRecord::getExpiresAt, now)
                .set(FileUploadRecord::getStatus, FileUploadStatus.EXPIRED));

        List<FileUploadRecord> candidates = fileUploadRecordMapper.selectList(new LambdaQueryWrapper<FileUploadRecord>()
                .eq(FileUploadRecord::getFileType, FileUploadType.AUDIO)
                .and(query -> query.eq(FileUploadRecord::getStatus, FileUploadStatus.EXPIRED)
                        .or().eq(FileUploadRecord::getStatus, FileUploadStatus.BOUND)
                        .le(FileUploadRecord::getExpiresAt, now)
                        .isNull(FileUploadRecord::getTempCleanedAt)
                        .likeRight(FileUploadRecord::getObjectKey, StorageFileUtil.TEMP_AUDIO_PREFIX))
                .orderByAsc(FileUploadRecord::getExpiresAt, FileUploadRecord::getId)
                .last("LIMIT " + BATCH_LIMIT));

        int cleaned = 0;
        int failed = 0;
        List<String> failureReasons = new ArrayList<>();

        for (FileUploadRecord candidate : candidates) {
            FileUploadRecord locked = fileUploadRecordMapper.selectByIdForUpdate(candidate.getId());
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
                            StorageFileUtil.toFinalAudioKey(locked.getObjectKey()));
                }
                LambdaUpdateWrapper<FileUploadRecord> cleanup = new LambdaUpdateWrapper<FileUploadRecord>()
                        .eq(FileUploadRecord::getId, locked.getId())
                        .eq(FileUploadRecord::getStatus, locked.getStatus())
                        .set(FileUploadRecord::getTempCleanedAt, now);
                if (expired) {
                    cleanup.set(FileUploadRecord::getStatus, FileUploadStatus.CLEANED);
                }
                if (fileUploadRecordMapper.update(null, cleanup) == 1) {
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
        return new CleanupResult(markedExpired, cleaned, failed, List.copyOf(failureReasons));
    }

    private static boolean canCleanBoundTemp(FileUploadRecord record, LocalDateTime now) {
        return record.getStatus() == FileUploadStatus.BOUND && record.getTempCleanedAt() == null
                && record.getExpiresAt() != null && !record.getExpiresAt().isAfter(now)
                && isTemporaryKey(record.getObjectKey()) && record.getFinalObjectKey() != null
                && !record.getObjectKey().equals(record.getFinalObjectKey());
    }

    private static boolean isTemporaryKey(String key) {
        return key != null && key.startsWith(StorageFileUtil.TEMP_AUDIO_PREFIX);
    }

    /**
     * 本轮上传清理的统计结果
     */
    @Data
    @AllArgsConstructor
    public static class CleanupResult {

        private int markedExpired;

        private int cleaned;

        private int failed;

        private List<String> failureReasons;
    }
}
