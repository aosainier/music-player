package com.example.firstspringboot.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.FileUploadType;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文件上传记录实体类
 */
@Data
@TableName("file_upload_record")
public class FileUploadRecord {

    /**
     * 上传记录ID
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 上传用户ID
     */
    private Long uploaderId;

    /**
     * 存储桶名称
     */
    private String bucket;

    /**
     * 上传时的对象键
     */
    private String objectKey;

    /**
     * 文件绑定后的最终对象键
     */
    private String finalObjectKey;

    /**
     * 文件业务类型
     */
    private FileUploadType fileType;

    /**
     * 文件的媒体类型
     */
    private String contentType;

    /**
     * 申报的文件大小（字节）
     */
    private Long declaredSize;

    /**
     * 实际文件大小（字节）
     */
    private Long actualSize;

    /**
     * 存储服务返回的对象ETag
     */
    private String objectEtag;

    /**
     * 上传记录状态
     */
    private FileUploadStatus status;

    /**
     * 关联的歌曲ID或用户ID
     */
    private Long boundTargetId;

    /**
     * 创建时间
     */
    private LocalDateTime createdAt;

    /**
     * 上传记录过期时间
     */
    private LocalDateTime expiresAt;

    /**
     * 临时文件清理时间
     */
    private LocalDateTime tempCleanedAt;

    /**
     * 更新时间，由数据库维护
     */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private LocalDateTime updatedAt;
}
