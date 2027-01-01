package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * 大音频预签名 PUT 直传凭证。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PresignUploadVO {

    @ToString.Exclude
    private String uploadUrl;

    private String bucket;

    private String objectKey;

    private String method;

    private String contentType;

    /**
     * 有效期（秒）
     */
    private int expiresInSeconds;

    /**
     * 允许上传的最大文件大小（字节）
     */
    private long maxSizeBytes;

    private String objectUrl;
}
