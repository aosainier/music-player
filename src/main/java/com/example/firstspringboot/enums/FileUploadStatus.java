package com.example.firstspringboot.enums;

/**
 * 文件上传记录的生命周期状态
 */
public enum FileUploadStatus {

    UPLOADING,

    /**
     * 上传文件已通过服务端校验
     */
    VERIFIED,

    /**
     * 文件已关联到业务对象
     */
    BOUND,

    /**
     * 上传记录已过期，等待清理
     */
    EXPIRED,

    /**
     * 过期文件已清理
     */
    CLEANED
}
