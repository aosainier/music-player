package com.example.firstspringboot.service;

import com.example.firstspringboot.service.impl.LyricAudioServiceImpl;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 将数据库中的音频地址解析为管理端可试听的 URL（对私有 MinIO 对象生成临时预签名 GET 地址）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AudioPreviewUrlResolver {

    private final ObjectProvider<StorageService> storageServiceProvider;

    public String resolve(Long songId, String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            return null;
        }
        String trimmed = rawUrl.trim();
        if (songId != null && LegacyAudioService.isLegacyUrl(trimmed)) {
            return LegacyAudioService.adminPreviewUrl(songId);
        }
        if (!trimmed.startsWith(LyricAudioServiceImpl.MINIO_PREFIX)) {
            return trimmed;
        }
        String rest = trimmed.substring(LyricAudioServiceImpl.MINIO_PREFIX.length());
        int slash = rest.indexOf('/');
        if (slash <= 0 || slash == rest.length() - 1) {
            return trimmed;
        }
        String bucket = rest.substring(0, slash).trim();
        String objectKey = rest.substring(slash + 1).trim();
        if (bucket.isEmpty() || objectKey.isEmpty() || objectKey.contains("..") || objectKey.contains("\\")) {
            return trimmed;
        }
        StorageService storage = storageServiceProvider == null ? null : storageServiceProvider.getIfAvailable();
        if (storage == null) {
            return trimmed;
        }
        try {
            return storage.presignAudioRead(bucket, objectKey);
        } catch (RuntimeException e) {
            log.warn("生成音频试听地址失败，回退原始地址 (bucket={}, key={}): {}", bucket, objectKey, e.toString());
            return trimmed;
        }
    }
}
