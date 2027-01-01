package com.example.firstspringboot.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 普通文件（头像、封面）上传结果。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FileUploadVO {

    private String url;

    private String bucket;

    private String objectKey;

    private String contentType;

    /**
     * 文件大小（字节）
     */
    private long size;
}
