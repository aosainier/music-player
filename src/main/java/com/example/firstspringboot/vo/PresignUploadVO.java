package com.example.firstspringboot.vo;

/**
 * 大音频预签名 PUT 直传凭证。
 */
public record PresignUploadVO(
        String uploadUrl,
        String bucket,
        String objectKey,
        String method,
        String contentType,
        int expiresInSeconds,
        long maxSizeBytes,
        String objectUrl
) {
}
