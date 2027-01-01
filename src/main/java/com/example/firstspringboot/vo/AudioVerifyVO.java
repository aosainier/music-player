package com.example.firstspringboot.vo;

import com.example.firstspringboot.enums.FileUploadStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 音频直传服务端校验结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AudioVerifyVO {

    private Long recordId;
    private String bucket;
    private String objectKey;
    private long actualSize;
    private String etag;
    private FileUploadStatus status;
}
