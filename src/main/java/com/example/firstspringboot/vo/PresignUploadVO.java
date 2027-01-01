package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 大音频预签名 PUT 直传凭证。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PresignUploadVO {

    private String uploadUrl;
    private String bucket;
    private String objectKey;
    private String method;
    private String contentType;
    private int expiresInSeconds;
    private long maxSizeBytes;
    private String objectUrl;
}
