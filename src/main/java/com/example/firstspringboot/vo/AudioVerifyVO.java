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

    /**
     * 服务端读取的文件大小（字节）
     */
    private long actualSize;

    private String etag;

    private FileUploadStatus status;
}
