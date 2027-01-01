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
        int markedExpired = markExpiredUploads(now);
        int cleaned = 0;
        List<String> failureReasons = new ArrayList<>();

        for (FileUploadRecord candidate : findCleanupCandidates(now)) {
            // 候选记录可能已被绑定，必须以加锁后的状态为准。
            FileUploadRecord locked = fileUploadRecordMapper.selectByIdForUpdate(candidate.getId());
            if (!canClean(locked, now)) {
                continue;
            }
            try {
                if (cleanRecord(locked, now)) {
                    cleaned++;
                }
            } catch (RuntimeException e) {
                String reason = locked.getBucket() + "/" + locked.getObjectKey() + ": " + e.getMessage();
                failureReasons.add(reason);
                log.warn("清理过期临时上传对象失败，将在下次调度重试：{}", reason);
            }
        }

        int failed = failureReasons.size();
        if (markedExpired > 0 || cleaned > 0 || failed > 0) {
            log.info("临时上传清理完成：标记过期={}，清理成功={}，清理失败={}", markedExpired, cleaned, failed);
        }
        return new CleanupResult(markedExpired, cleaned, failed, List.copyOf(failureReasons));
    }

    private int markExpiredUploads(LocalDateTime now) {
        return fileUploadRecordMapper.update(null, new LambdaUpdateWrapper<FileUploadRecord>()
                .eq(FileUploadRecord::getFileType, FileUploadType.AUDIO)
                .in(FileUploadRecord::getStatus, List.of(FileUploadStatus.UPLOADING, FileUploadStatus.VERIFIED))
                .le(FileUploadRecord::getExpiresAt, now)
                .set(FileUploadRecord::getStatus, FileUploadStatus.EXPIRED));
    }

    private List<FileUploadRecord> findCleanupCandidates(LocalDateTime now) {
        return fileUploadRecordMapper.selectList(new LambdaQueryWrapper<FileUploadRecord>()
                .eq(FileUploadRecord::getFileType, FileUploadType.AUDIO)
                .and(query -> query.eq(FileUploadRecord::getStatus, FileUploadStatus.EXPIRED)
                        .or().eq(FileUploadRecord::getStatus, FileUploadStatus.BOUND)
                        .le(FileUploadRecord::getExpiresAt, now)
                        .isNull(FileUploadRecord::getTempCleanedAt)
                        .likeRight(FileUploadRecord::getObjectKey, StorageFileUtil.TEMP_AUDIO_PREFIX))
                .orderByAsc(FileUploadRecord::getExpiresAt, FileUploadRecord::getId)
                .last("LIMIT " + BATCH_LIMIT));
    }

    private static boolean canClean(FileUploadRecord record, LocalDateTime now) {
        if (record == null || record.getFileType() != FileUploadType.AUDIO) {
            return false;
        }
        if (record.getStatus() == FileUploadStatus.EXPIRED) {
            return true;
        }
        // 已绑定的作品只能清理临时副本，不能删除正式音频。
        return record.getStatus() == FileUploadStatus.BOUND && record.getTempCleanedAt() == null
                && record.getExpiresAt() != null && !record.getExpiresAt().isAfter(now)
                && isTemporaryKey(record.getObjectKey()) && record.getFinalObjectKey() != null
                && !record.getObjectKey().equals(record.getFinalObjectKey());
    }

    private boolean cleanRecord(FileUploadRecord record, LocalDateTime now) {
        boolean expired = record.getStatus() == FileUploadStatus.EXPIRED;
        storageService.deleteObject(record.getBucket(), record.getObjectKey());
        if (expired && isTemporaryKey(record.getObjectKey())) {
            // 固化成功后若作品事务回滚，还需回收未关联的正式副本。
            storageService.deleteObject(record.getBucket(), StorageFileUtil.toFinalAudioKey(record.getObjectKey()));
        }
        LambdaUpdateWrapper<FileUploadRecord> cleanup = new LambdaUpdateWrapper<FileUploadRecord>()
                .eq(FileUploadRecord::getId, record.getId())
                .eq(FileUploadRecord::getStatus, record.getStatus())
                .set(FileUploadRecord::getTempCleanedAt, now);
        if (expired) {
            cleanup.set(FileUploadRecord::getStatus, FileUploadStatus.CLEANED);
        }
        return fileUploadRecordMapper.update(null, cleanup) == 1;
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

        /** 本轮新标记为过期的记录数 */
        private int markedExpired;

        /** 已删除对象并更新清理状态的记录数 */
        private int cleaned;

        /** 清理失败、等待重试的记录数 */
        private int failed;

        /** 失败对象的存储路径及异常信息 */
        private List<String> failureReasons;
    }
}
