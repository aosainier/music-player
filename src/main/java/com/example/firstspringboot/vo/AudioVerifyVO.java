package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.FileUploadStatus;

/**
 * 音频直传服务端校验结果。
 */
public record AudioVerifyVO(
        Long recordId,
        String bucket,
        String objectKey,
        long actualSize,
        String etag,
        FileUploadStatus status
) {
}
