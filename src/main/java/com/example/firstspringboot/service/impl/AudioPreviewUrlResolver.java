package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.dto.MinioLocationDTO;
import com.example.firstspringboot.service.StorageService;
import com.example.firstspringboot.utils.AudioUrlUtil;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 将数据库中的音频地址解析为管理端可试听的 URL（对私有 MinIO 对象生成临时预签名 GET 地址）。
 */
@Slf4j
@Component
@NoArgsConstructor
@AllArgsConstructor
public class AudioPreviewUrlResolver {

    @Autowired
    private ObjectProvider<StorageService> storageServiceProvider;

    public String resolve(Long songId, String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            return null;
        }
        String trimmed = rawUrl.trim();
        if (songId != null && AudioUrlUtil.isLegacyUrl(trimmed)) {
            return AudioUrlUtil.adminPreviewUrl(songId);
        }
        MinioLocationDTO location = AudioUrlUtil.parseMinioLocation(trimmed);
        if (location == null) {
            return trimmed;
        }
        String bucket = location.getBucket();
        String objectKey = location.getObjectKey();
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
