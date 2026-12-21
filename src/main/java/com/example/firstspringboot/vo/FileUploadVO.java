package com.example.firstspringboot.vo;

/**
 * 普通文件（头像、封面）上传结果。
 */
public record FileUploadVO(
        String url,
        String bucket,
        String objectKey,
        String contentType,
        long size
) {
}
